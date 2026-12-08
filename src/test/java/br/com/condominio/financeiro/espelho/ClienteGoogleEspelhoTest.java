package br.com.condominio.financeiro.espelho;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * Testes da FIN-081: armazenamento de refresh token fora do repositório, troca de código OAuth,
 * diagnóstico lendo título + localidade + cabeçalhos das 3 abas, busca/gravação de {@code fin_id},
 * envio ao Drive e padrão {@code DESLIGADO}.
 */
class ClienteGoogleEspelhoTest {

  @Test
  void modoPadraoEhDesligado() {
    EspelhoProperties props = new EspelhoProperties();
    assertThat(props.getModo()).isEqualTo(ModoEspelho.DESLIGADO);
  }

  @Test
  void armazenamentoSalvaELeRefreshTokenForaDoRepositorio(@TempDir Path dir) {
    Path arquivo = dir.resolve("subpasta").resolve("google-token.json");
    ArmazenamentoTokenGoogle storage = new ArmazenamentoTokenGoogle(arquivo);

    assertThat(storage.lerRefreshToken()).isEmpty();
    storage.salvarRefreshToken("1//refresh-token-teste-xyz");
    assertThat(storage.lerRefreshToken()).contains("1//refresh-token-teste-xyz");
  }

  @Test
  void autorizadorMontaUrlETrocaCodigoPorRefreshToken(@TempDir Path dir) {
    EspelhoProperties props = new EspelhoProperties();
    props.setClientId("client-id-teste");
    props.setClientSecret("client-secret-teste");
    props.setOauthCallbackPort(8888);
    props.setOauthTokenUrl("https://oauth2.teste/token");

    ArmazenamentoTokenGoogle storage = new ArmazenamentoTokenGoogle(dir.resolve("token.json"));
    RestClient.Builder builder = RestClient.builder();
    MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();

    servidor
        .expect(requestTo("https://oauth2.teste/token"))
        .andExpect(method(HttpMethod.POST))
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_FORM_URLENCODED))
        .andRespond(
            withSuccess(
                "{\"access_token\":\"ya29.abc\",\"refresh_token\":\"1//novo-refresh\"}",
                MediaType.APPLICATION_JSON));

    AutorizadorOAuthGoogle autorizador = new AutorizadorOAuthGoogle(props, storage, builder);
    String url = autorizador.montarUrlAutorizacao("estado-123");
    assertThat(url)
        .contains("client_id=client-id-teste")
        .contains("access_type=offline")
        .contains("prompt=consent")
        .contains("spreadsheets")
        .contains("drive.file")
        .contains("state=estado-123");

    autorizador.trocarCodigoESalvar("codigo-oauth", autorizador.redirectUri());
    servidor.verify();
    assertThat(storage.lerRefreshToken()).contains("1//novo-refresh");
  }

  @Test
  void diagnosticoLeTituloLocalidadeECabecalhosDasTresAbas() {
    EspelhoProperties props = new EspelhoProperties();
    props.setSheetsBaseUrl("https://sheets.teste");
    props.getPlanilha().setId("planilha-copia-123");

    RestClient.Builder builder = RestClient.builder();
    MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();

    servidor
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/planilha-copia-123"
                    + "?fields=properties(title,locale),sheets(properties(sheetId,title))"))
        .andExpect(method(HttpMethod.GET))
        .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer token-ok"))
        .andRespond(
            withSuccess(
                """
                {
                  "properties": {"title": "FinRPP - Cópia Teste", "locale": "pt_BR"},
                  "sheets": [
                    {"properties": {"sheetId": 10, "title": "Despesas"}},
                    {"properties": {"sheetId": 20, "title": "Entradas"}},
                    {"properties": {"sheetId": 30, "title": "Fundo de Reserva/Poupança"}}
                  ]
                }
                """,
                MediaType.APPLICATION_JSON));

    servidor
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/planilha-copia-123/values/"
                    + "Despesas%21A1%3AP1?valueRenderOption=UNFORMATTED_VALUE&dateTimeRenderOption=FORMATTED_STRING"))
        .andExpect(method(HttpMethod.GET))
        .andRespond(
            withSuccess(
                "{\"values\":[[\"Carimbo de data/hora\",\"Recebedor\"]]}",
                MediaType.APPLICATION_JSON));

    servidor
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/planilha-copia-123/values/"
                    + "Entradas%21A1%3AI1?valueRenderOption=UNFORMATTED_VALUE&dateTimeRenderOption=FORMATTED_STRING"))
        .andExpect(method(HttpMethod.GET))
        .andRespond(
            withSuccess(
                "{\"values\":[[\"Carimbo de data/hora\",\"Pagante\"]]}",
                MediaType.APPLICATION_JSON));

    servidor
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/planilha-copia-123/values/"
                    + "Fundo%20de%20Reserva%2FPoupan%C3%A7a%21A1%3AJ1"
                    + "?valueRenderOption=UNFORMATTED_VALUE&dateTimeRenderOption=FORMATTED_STRING"))
        .andExpect(method(HttpMethod.GET))
        .andRespond(
            withSuccess(
                "{\"values\":[[\"Carimbo de data/hora\",\"Movimentação\"]]}",
                MediaType.APPLICATION_JSON));

    ClienteSheets sheets = new ClienteSheets(builder, props, () -> "token-ok");
    DiagnosticoEspelho diagnostico = new DiagnosticoEspelho(sheets, props);
    DiagnosticoEspelho.ResultadoDiagnostico resultado = diagnostico.executar();

    servidor.verify();
    assertThat(resultado.titulo()).isEqualTo("FinRPP - Cópia Teste");
    assertThat(resultado.locale()).isEqualTo("pt_BR");
    assertThat(resultado.abas()).hasSize(3);
    assertThat(resultado.abas().get(0).cabecalhos())
        .containsExactly("Carimbo de data/hora", "Recebedor");
    assertThat(resultado.abas().get(2).nome()).isEqualTo("Fundo de Reserva/Poupança");
  }

  @Test
  void clienteSheetsBuscaEGravaDeveloperMetadataFinId() {
    EspelhoProperties props = new EspelhoProperties();
    props.setSheetsBaseUrl("https://sheets.teste");

    RestClient.Builder builder = RestClient.builder();
    MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();

    servidor
        .expect(requestTo("https://sheets.teste/v4/spreadsheets/plan-1/developerMetadata:search"))
        .andExpect(method(HttpMethod.POST))
        .andRespond(
            withSuccess(
                """
                {
                  "matchedDeveloperMetadata": [{
                    "developerMetadata": {
                      "metadataKey": "fin_id",
                      "metadataValue": "D0601",
                      "location": {
                        "dimensionRange": {
                          "sheetId": 10,
                          "dimension": "ROWS",
                          "startIndex": 897,
                          "endIndex": 898
                        }
                      }
                    }
                  }]
                }
                """,
                MediaType.APPLICATION_JSON));

    servidor
        .expect(requestTo("https://sheets.teste/v4/spreadsheets/plan-1:batchUpdate"))
        .andExpect(method(HttpMethod.POST))
        .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

    ClienteSheets sheets = new ClienteSheets(builder, props, () -> "token-ok");
    Optional<Integer> linha = sheets.buscarLinhaPorFinId("plan-1", 10, "D0601");
    assertThat(linha).contains(898);

    sheets.gravarFinIdNaLinha("plan-1", 10, 898, "D0601");
    servidor.verify();
  }

  @Test
  void clienteDriveCriaPastaEEnviaArquivo() {
    EspelhoProperties props = new EspelhoProperties();
    props.setDriveBaseUrl("https://drive.teste");

    RestClient.Builder builder = RestClient.builder();
    MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();

    servidor
        .expect(
            requestTo(
                "https://drive.teste/drive/v3/files?q=name%20%3D%20%27Comprovantes%27%20and%20mimeType%20%3D%20%27application%2Fvnd.google-apps.folder%27%20and%20trashed%20%3D%20false&fields=files(id,name)"))
        .andExpect(method(HttpMethod.GET))
        .andRespond(withSuccess("{\"files\":[]}", MediaType.APPLICATION_JSON));

    servidor
        .expect(requestTo("https://drive.teste/drive/v3/files?fields=id,name"))
        .andExpect(method(HttpMethod.POST))
        .andRespond(
            withSuccess(
                "{\"id\":\"pasta-1\",\"name\":\"Comprovantes\"}", MediaType.APPLICATION_JSON));

    servidor
        .expect(
            requestTo(
                "https://drive.teste/upload/drive/v3/files?uploadType=multipart&fields=id,webViewLink"))
        .andExpect(method(HttpMethod.POST))
        .andRespond(
            withSuccess(
                "{\"id\":\"arq-1\",\"webViewLink\":\"https://drive.google.com/file/d/arq-1/view\"}",
                MediaType.APPLICATION_JSON));

    ClienteDrive drive = new ClienteDrive(builder, props, () -> "token-ok");
    String pastaId = drive.garantirPasta("Comprovantes");
    assertThat(pastaId).isEqualTo("pasta-1");

    String link =
        drive.enviarArquivo(
            pastaId, "nf.pdf", "application/pdf", "%PDF-1.4".getBytes(StandardCharsets.US_ASCII));
    assertThat(link).isEqualTo("https://drive.google.com/file/d/arq-1/view");
    servidor.verify();
  }

  @Test
  void credencialSemConfiguracaoOuSemTokenFalhaComMensagemClara(@TempDir Path dir) {
    EspelhoProperties props = new EspelhoProperties();
    ArmazenamentoTokenGoogle storage = new ArmazenamentoTokenGoogle(dir.resolve("ausente.json"));
    CredencialGoogle credencial = new CredencialGoogle(props, storage);

    assertThatThrownBy(credencial::obterAccessToken)
        .isInstanceOf(ErroEspelhoException.class)
        .hasMessageContaining("ESPELHO_CLIENT_ID");

    props.setClientId("cid");
    props.setClientSecret("csec");
    assertThatThrownBy(credencial::obterAccessToken)
        .isInstanceOf(ErroEspelhoException.class)
        .hasMessageContaining("espelho-auth");
  }
}
