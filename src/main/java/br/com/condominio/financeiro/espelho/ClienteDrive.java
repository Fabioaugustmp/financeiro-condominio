package br.com.condominio.financeiro.espelho;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

/**
 * Cliente REST fino para Google Drive API v3 usando {@link RestClient} do Spring (FIN-081). Cria a
 * pasta própria do sistema e envia comprovantes com escopo {@code drive.file}.
 */
public class ClienteDrive {

  private static final String MIME_PASTA = "application/vnd.google-apps.folder";

  private final RestClient http;
  private final ProvedorTokenGoogle tokens;

  public ClienteDrive(
      RestClient.Builder builder, EspelhoProperties props, ProvedorTokenGoogle tokens) {
    this.http = builder.baseUrl(props.getDriveBaseUrl()).build();
    this.tokens = tokens;
  }

  /** Localiza a pasta pelo nome ou cria uma nova no Drive da conta autorizada. */
  public String garantirPasta(String nomePasta) {
    String nomeEscapado = nomePasta.replace("'", "\\'");
    String query =
        "name = '" + nomeEscapado + "' and mimeType = '" + MIME_PASTA + "' and trashed = false";
    ListaArquivos lista =
        http.get()
            .uri("/drive/v3/files?q={q}&fields=files(id,name)", query)
            .header(HttpHeaders.AUTHORIZATION, bearer())
            .retrieve()
            .body(ListaArquivos.class);
    if (lista != null && lista.files() != null && !lista.files().isEmpty()) {
      return lista.files().get(0).id();
    }
    ArquivoDrive criado =
        http.post()
            .uri("/drive/v3/files?fields=id,name")
            .header(HttpHeaders.AUTHORIZATION, bearer())
            .contentType(MediaType.APPLICATION_JSON)
            .body(Map.of("name", nomePasta, "mimeType", MIME_PASTA))
            .retrieve()
            .body(ArquivoDrive.class);
    if (criado == null || criado.id() == null || criado.id().isBlank()) {
      throw new ErroEspelhoException("Google Drive não retornou o ID da pasta criada.");
    }
    return criado.id();
  }

  /** Envia um arquivo para a pasta do sistema e devolve o link de visualização no Drive. */
  public String enviarArquivo(
      String pastaId, String nomeArquivo, String mimeType, byte[] conteudo) {
    String fronteira = "fin-espelho-boundary";
    String tipo = mimeType == null || mimeType.isBlank() ? "application/octet-stream" : mimeType;
    String metadados =
        "{\"name\":\""
            + escaparJson(nomeArquivo)
            + "\",\"parents\":[\""
            + escaparJson(pastaId)
            + "\"]}";
    byte[] corpo = montarMultipart(fronteira, metadados, tipo, conteudo);
    ArquivoDrive enviado =
        http.post()
            .uri("/upload/drive/v3/files?uploadType=multipart&fields=id,webViewLink")
            .header(HttpHeaders.AUTHORIZATION, bearer())
            .contentType(MediaType.parseMediaType("multipart/related; boundary=" + fronteira))
            .body(corpo)
            .retrieve()
            .body(ArquivoDrive.class);
    if (enviado == null || enviado.id() == null || enviado.id().isBlank()) {
      throw new ErroEspelhoException("Google Drive não retornou o ID do arquivo enviado.");
    }
    if (enviado.webViewLink() != null && !enviado.webViewLink().isBlank()) {
      return enviado.webViewLink();
    }
    return "https://drive.google.com/file/d/" + enviado.id() + "/view";
  }

  private static byte[] montarMultipart(
      String fronteira, String metadadosJson, String mimeType, byte[] conteudo) {
    try {
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      out.write(("--" + fronteira + "\r\n").getBytes(StandardCharsets.UTF_8));
      out.write(
          "Content-Type: application/json; charset=UTF-8\r\n\r\n".getBytes(StandardCharsets.UTF_8));
      out.write(metadadosJson.getBytes(StandardCharsets.UTF_8));
      out.write(("\r\n--" + fronteira + "\r\n").getBytes(StandardCharsets.UTF_8));
      out.write(("Content-Type: " + mimeType + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
      out.write(conteudo);
      out.write(("\r\n--" + fronteira + "--\r\n").getBytes(StandardCharsets.UTF_8));
      return out.toByteArray();
    } catch (IOException e) {
      throw new ErroEspelhoException("Falha ao montar requisição de envio ao Drive.", e);
    }
  }

  private String bearer() {
    return "Bearer " + tokens.obterAccessToken();
  }

  private static String escaparJson(String texto) {
    return texto.replace("\\", "\\\\").replace("\"", "\\\"");
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record ListaArquivos(List<ArquivoDrive> files) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record ArquivoDrive(String id, String name, String webViewLink) {}
}
