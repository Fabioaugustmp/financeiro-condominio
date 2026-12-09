package br.com.condominio.financeiro.armazenamento;

import java.net.URI;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/** Ativa o armazenamento S3-compatível quando {@code armazenamento.tipo=s3} (padrão em prod). */
@Configuration
@ConditionalOnProperty(name = "armazenamento.tipo", havingValue = "s3")
@EnableConfigurationProperties(S3ArmazenamentoProperties.class)
class S3ArmazenamentoConfig {

  @Bean(destroyMethod = "close")
  S3Client s3Client(S3ArmazenamentoProperties props) {
    S3ClientBuilder builder =
        S3Client.builder()
            .httpClientBuilder(UrlConnectionHttpClient.builder())
            .region(Region.of(props.getRegiao()))
            .credentialsProvider(credenciais(props))
            .serviceConfiguration(
                S3Configuration.builder().pathStyleAccessEnabled(props.isPathStyle()).build());
    if (props.getEndpoint() != null && !props.getEndpoint().isBlank()) {
      builder.endpointOverride(URI.create(props.getEndpoint().trim()));
    }
    return builder.build();
  }

  @Bean(destroyMethod = "close")
  S3Presigner s3Presigner(S3ArmazenamentoProperties props) {
    S3Presigner.Builder builder =
        S3Presigner.builder()
            .region(Region.of(props.getRegiao()))
            .credentialsProvider(credenciais(props))
            .serviceConfiguration(
                S3Configuration.builder().pathStyleAccessEnabled(props.isPathStyle()).build());
    if (props.getEndpoint() != null && !props.getEndpoint().isBlank()) {
      builder.endpointOverride(URI.create(props.getEndpoint().trim()));
    }
    return builder.build();
  }

  @Bean
  ArmazenamentoArquivos s3Armazenamento(
      S3Client s3Client, S3Presigner s3Presigner, S3ArmazenamentoProperties props) {
    return new S3Armazenamento(s3Client, s3Presigner, props.getBucket(), props.getPrefixo());
  }

  private static AwsCredentialsProvider credenciais(S3ArmazenamentoProperties props) {
    if (props.getAccessKey() != null
        && !props.getAccessKey().isBlank()
        && props.getSecretKey() != null
        && !props.getSecretKey().isBlank()) {
      return StaticCredentialsProvider.create(
          AwsBasicCredentials.create(props.getAccessKey().trim(), props.getSecretKey().trim()));
    }
    return DefaultCredentialsProvider.builder().build();
  }
}
