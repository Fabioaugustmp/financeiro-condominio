package br.com.condominio.financeiro.armazenamento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/**
 * Teste de integração da FIN-069 com servidor S3-compatível real (VersityGW) via Testcontainers:
 * upload validado, leitura por chave, recusa de tipo inválido e entrega via URL pré-assinada S3 sem
 * credenciais.
 */
@Testcontainers
class S3ArmazenamentoIntegracaoTest {

  private static final String ACCESS_KEY = "teste-s3-access";
  private static final String SECRET_KEY = "teste-s3-secret-123";
  private static final String BUCKET = "comprovantes-teste";

  @Container
  @SuppressWarnings("resource")
  static final GenericContainer<?> S3_SERVIDOR =
      new GenericContainer<>("versity/versitygw:v1.11.0")
          .withExposedPorts(7070)
          .withEnv("ROOT_ACCESS_KEY", ACCESS_KEY)
          .withEnv("ROOT_SECRET_KEY", SECRET_KEY)
          .withCommand("posix", "/tmp")
          .waitingFor(Wait.forListeningPort());

  @Test
  void salvaLeEGeraUrlPreAssinadaNoServidorS3() throws Exception {
    URI endpoint =
        URI.create("http://" + S3_SERVIDOR.getHost() + ":" + S3_SERVIDOR.getMappedPort(7070));
    StaticCredentialsProvider creds =
        StaticCredentialsProvider.create(AwsBasicCredentials.create(ACCESS_KEY, SECRET_KEY));
    S3Configuration s3Cfg = S3Configuration.builder().pathStyleAccessEnabled(true).build();

    try (S3Client client =
            S3Client.builder()
                .httpClientBuilder(UrlConnectionHttpClient.builder())
                .endpointOverride(endpoint)
                .region(Region.US_EAST_1)
                .credentialsProvider(creds)
                .serviceConfiguration(s3Cfg)
                .build();
        S3Presigner presigner =
            S3Presigner.builder()
                .endpointOverride(endpoint)
                .region(Region.US_EAST_1)
                .credentialsProvider(creds)
                .serviceConfiguration(s3Cfg)
                .build()) {

      client.createBucket(CreateBucketRequest.builder().bucket(BUCKET).build());
      S3Armazenamento armazenamento =
          new S3Armazenamento(client, presigner, BUCKET, "comprovantes/");

      byte[] pdf =
          "%PDF-1.7\n1 0 obj<< /Title (Comprovante S3) >>endobj\ntrailer<<>>\n%%EOF\n"
              .getBytes(StandardCharsets.US_ASCII);

      ArquivoArmazenado salvo = armazenamento.salvar(new ArquivoEnviado("nf-s3.pdf", pdf));
      assertThat(salvo.tipo()).isEqualTo("application/pdf");
      assertThat(salvo.chave()).endsWith(".pdf");
      assertThat(salvo.tamanho()).isEqualTo(pdf.length);

      assertThat(armazenamento.abrir(salvo.chave())).isEqualTo(pdf);

      // URL pré-assinada S3 baixa o arquivo sem precisar de credenciais
      String urlAssinada = armazenamento.urlAssinada(salvo.chave(), Duration.ofMinutes(5));
      assertThat(urlAssinada).startsWith(endpoint.toString());
      HttpResponse<byte[]> resp =
          HttpClient.newHttpClient()
              .send(
                  HttpRequest.newBuilder(URI.create(urlAssinada)).GET().build(),
                  HttpResponse.BodyHandlers.ofByteArray());
      assertThat(resp.statusCode()).isEqualTo(200);
      assertThat(resp.body()).isEqualTo(pdf);

      // Validação de tipo proibido continua valendo no S3
      assertThatThrownBy(() ->
              armazenamento.salvar(
                  new ArquivoEnviado(
                      "exe.pdf", "MZ\u0090\u0000".getBytes(StandardCharsets.ISO_8859_1))))
          .isInstanceOf(ArquivoInvalidoException.class);
    }
  }
}
