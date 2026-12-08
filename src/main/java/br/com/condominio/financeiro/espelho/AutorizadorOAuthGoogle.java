package br.com.condominio.financeiro.espelho;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

/**
 * Fluxo OAuth2 de autorização única (FIN-081). Abre um servidor HTTP temporário na porta de retorno
 * mapeada do contêiner {@code ferramentas}, troca o código pelo {@code refresh_token} e grava em
 * {@code ESPELHO_TOKEN_PATH}.
 */
public class AutorizadorOAuthGoogle {

  public static final String ESCOPOS =
      "https://www.googleapis.com/auth/spreadsheets https://www.googleapis.com/auth/drive.file";

  private final EspelhoProperties props;
  private final ArmazenamentoTokenGoogle armazenamento;
  private final RestClient http;

  public AutorizadorOAuthGoogle(
      EspelhoProperties props, ArmazenamentoTokenGoogle armazenamento, RestClient.Builder builder) {
    this.props = props;
    this.armazenamento = armazenamento;
    this.http = builder.build();
  }

  public String redirectUri() {
    return "http://localhost:" + props.getOauthCallbackPort() + "/callback";
  }

  public String montarUrlAutorizacao(String state) {
    exigirCredenciaisCliente();
    return props.getOauthAuthUrl()
        + "?client_id="
        + enc(props.getClientId())
        + "&redirect_uri="
        + enc(redirectUri())
        + "&response_type=code"
        + "&scope="
        + enc(ESCOPOS)
        + "&access_type=offline"
        + "&prompt=consent"
        + "&state="
        + enc(state);
  }

  /** Troca o código OAuth devolvido pelo Google pelo refresh token e salva no armazenamento. */
  public void trocarCodigoESalvar(String codigo, String redirectUri) {
    exigirCredenciaisCliente();
    MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
    form.add("code", codigo);
    form.add("client_id", props.getClientId());
    form.add("client_secret", props.getClientSecret());
    form.add("redirect_uri", redirectUri);
    form.add("grant_type", "authorization_code");

    RespostaToken resposta =
        http.post()
            .uri(props.getOauthTokenUrl())
            .contentType(MediaType.APPLICATION_FORM_URLENCODED)
            .body(form)
            .retrieve()
            .body(RespostaToken.class);
    if (resposta == null || resposta.refreshToken() == null || resposta.refreshToken().isBlank()) {
      throw new ErroEspelhoException(
          "Google não devolveu refresh_token. Revogue o acesso anterior na conta Google e tente novamente.");
    }
    armazenamento.salvarRefreshToken(resposta.refreshToken());
  }

  /** Executa o fluxo interativo local aguardando o retorno do navegador por até 5 minutos. */
  public void executarFluxoInterativo() {
    exigirCredenciaisCliente();
    String state = gerarState();
    String url = montarUrlAutorizacao(state);
    CompletableFuture<String> codigoFuturo = new CompletableFuture<>();
    HttpServer servidor;
    try {
      servidor =
          HttpServer.create(new InetSocketAddress("0.0.0.0", props.getOauthCallbackPort()), 0);
    } catch (IOException e) {
      throw new ErroEspelhoException(
          "Não foi possível abrir a porta "
              + props.getOauthCallbackPort()
              + " para o retorno OAuth.",
          e);
    }
    servidor.createContext(
        "/callback",
        exchange -> {
          Map<String, String> params = lerQuery(exchange.getRequestURI().getRawQuery());
          String erro = params.get("error");
          String stateRecebido = params.get("state");
          String codigo = params.get("code");
          String mensagem;
          int status;
          if (erro != null) {
            status = 400;
            mensagem = "Autorização recusada: " + erro;
            codigoFuturo.completeExceptionally(new ErroEspelhoException(mensagem));
          } else if (!state.equals(stateRecebido) || codigo == null || codigo.isBlank()) {
            status = 400;
            mensagem = "Retorno OAuth inválido (state ou code ausente).";
            codigoFuturo.completeExceptionally(new ErroEspelhoException(mensagem));
          } else {
            status = 200;
            mensagem = "Autorização concluída. Você pode fechar esta aba e voltar ao terminal.";
            codigoFuturo.complete(codigo);
          }
          byte[] bytes = mensagem.getBytes(StandardCharsets.UTF_8);
          exchange.getResponseHeaders().add("Content-Type", "text/plain; charset=UTF-8");
          exchange.sendResponseHeaders(status, bytes.length);
          exchange.getResponseBody().write(bytes);
          exchange.close();
        });
    servidor.start();
    try {
      System.out.println();
      System.out.println("Abra esta URL no navegador com a conta dona da planilha FinRPP:");
      System.out.println(url);
      System.out.println();
      System.out.println("Aguardando retorno em " + redirectUri() + " ...");
      String codigo = codigoFuturo.get(5, TimeUnit.MINUTES);
      trocarCodigoESalvar(codigo, redirectUri());
      System.out.println("Token gravado com sucesso em " + armazenamento.caminho());
    } catch (ErroEspelhoException e) {
      throw e;
    } catch (Exception e) {
      throw new ErroEspelhoException("Falha ao concluir a autorização OAuth com o Google.", e);
    } finally {
      servidor.stop(1);
    }
  }

  private void exigirCredenciaisCliente() {
    if (props.getClientId().isBlank() || props.getClientSecret().isBlank()) {
      throw new ErroEspelhoException(
          "Configure ESPELHO_CLIENT_ID e ESPELHO_CLIENT_SECRET no .env antes de autorizar.");
    }
  }

  private static String gerarState() {
    byte[] bytes = new byte[18];
    new SecureRandom().nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  private static String enc(String valor) {
    return URLEncoder.encode(valor, StandardCharsets.UTF_8);
  }

  private static Map<String, String> lerQuery(String rawQuery) {
    Map<String, String> mapa = new HashMap<>();
    if (rawQuery == null || rawQuery.isBlank()) {
      return mapa;
    }
    for (String par : rawQuery.split("&")) {
      int idx = par.indexOf('=');
      if (idx > 0) {
        String chave = URLDecoder.decode(par.substring(0, idx), StandardCharsets.UTF_8);
        String valor = URLDecoder.decode(par.substring(idx + 1), StandardCharsets.UTF_8);
        mapa.put(chave, valor);
      }
    }
    return mapa;
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record RespostaToken(
      @JsonProperty("access_token") String accessToken,
      @JsonProperty("refresh_token") String refreshToken) {}
}
