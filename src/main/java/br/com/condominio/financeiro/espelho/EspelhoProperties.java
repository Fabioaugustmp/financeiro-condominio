package br.com.condominio.financeiro.espelho;

import java.nio.file.Path;
import java.time.LocalDate;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configurações da integração de espelho com a planilha Google FinRPP (FIN-081). Nenhum segredo é
 * versionado: client ID, client secret e caminho do token vêm do ambiente.
 */
@ConfigurationProperties(prefix = "espelho")
public class EspelhoProperties {

  private ModoEspelho modo = ModoEspelho.DESLIGADO;
  private Planilha planilha = new Planilha();
  private String tokenPath = "/espelho-token/google-token.json";
  private String clientId = "";
  private String clientSecret = "";
  private int oauthCallbackPort = 8888;
  private String sheetsBaseUrl = "https://sheets.googleapis.com";
  private String driveBaseUrl = "https://www.googleapis.com";
  private String oauthTokenUrl = "https://oauth2.googleapis.com/token";
  private String oauthAuthUrl = "https://accounts.google.com/o/oauth2/v2/auth";
  private String pastaComprovantes = "Comprovantes - Sistema Financeiro";
  private LocalDate dataVirada;

  public static EspelhoProperties doAmbiente() {
    EspelhoProperties p = new EspelhoProperties();
    String modoEnv = System.getenv("ESPELHO_MODO");
    if (modoEnv != null && !modoEnv.isBlank()) {
      p.setModo(ModoEspelho.valueOf(modoEnv.trim().toUpperCase()));
    }
    p.getPlanilha().setId(envOuVazio("ESPELHO_PLANILHA_ID"));
    String tokenEnv = System.getenv("ESPELHO_TOKEN_PATH");
    if (tokenEnv != null && !tokenEnv.isBlank()) {
      p.setTokenPath(tokenEnv.trim());
    }
    p.setClientId(envOuVazio("ESPELHO_CLIENT_ID"));
    p.setClientSecret(envOuVazio("ESPELHO_CLIENT_SECRET"));
    String portaEnv = System.getenv("ESPELHO_OAUTH_PORT");
    if (portaEnv != null && !portaEnv.isBlank()) {
      p.setOauthCallbackPort(Integer.parseInt(portaEnv.trim()));
    }
    return p;
  }

  private static String envOuVazio(String nome) {
    String v = System.getenv(nome);
    return v == null ? "" : v.trim();
  }

  public Path tokenFile() {
    return Path.of(tokenPath);
  }

  public ModoEspelho getModo() {
    return modo;
  }

  public void setModo(ModoEspelho modo) {
    this.modo = modo == null ? ModoEspelho.DESLIGADO : modo;
  }

  public Planilha getPlanilha() {
    return planilha;
  }

  public void setPlanilha(Planilha planilha) {
    this.planilha = planilha == null ? new Planilha() : planilha;
  }

  public String getTokenPath() {
    return tokenPath;
  }

  public void setTokenPath(String tokenPath) {
    this.tokenPath = tokenPath;
  }

  public String getClientId() {
    return clientId;
  }

  public void setClientId(String clientId) {
    this.clientId = clientId == null ? "" : clientId.trim();
  }

  public String getClientSecret() {
    return clientSecret;
  }

  public void setClientSecret(String clientSecret) {
    this.clientSecret = clientSecret == null ? "" : clientSecret.trim();
  }

  public int getOauthCallbackPort() {
    return oauthCallbackPort;
  }

  public void setOauthCallbackPort(int oauthCallbackPort) {
    this.oauthCallbackPort = oauthCallbackPort;
  }

  public String getSheetsBaseUrl() {
    return sheetsBaseUrl;
  }

  public void setSheetsBaseUrl(String sheetsBaseUrl) {
    this.sheetsBaseUrl = sheetsBaseUrl;
  }

  public String getDriveBaseUrl() {
    return driveBaseUrl;
  }

  public void setDriveBaseUrl(String driveBaseUrl) {
    this.driveBaseUrl = driveBaseUrl;
  }

  public String getOauthTokenUrl() {
    return oauthTokenUrl;
  }

  public void setOauthTokenUrl(String oauthTokenUrl) {
    this.oauthTokenUrl = oauthTokenUrl;
  }

  public String getOauthAuthUrl() {
    return oauthAuthUrl;
  }

  public void setOauthAuthUrl(String oauthAuthUrl) {
    this.oauthAuthUrl = oauthAuthUrl;
  }

  public String getPastaComprovantes() {
    return pastaComprovantes;
  }

  public void setPastaComprovantes(String pastaComprovantes) {
    this.pastaComprovantes = pastaComprovantes;
  }

  public LocalDate getDataVirada() {
    return dataVirada;
  }

  public void setDataVirada(LocalDate dataVirada) {
    this.dataVirada = dataVirada;
  }

  public static class Planilha {
    private String id = "";

    public String getId() {
      return id;
    }

    public void setId(String id) {
      this.id = id == null ? "" : id.trim();
    }
  }
}
