package br.com.condominio.financeiro.espelho;

import com.google.auth.oauth2.AccessToken;
import com.google.auth.oauth2.UserCredentials;
import java.io.IOException;

/**
 * Credencial OAuth2 de usuário usando {@code google-auth-library-oauth2-http} (FIN-081). Lê o
 * refresh token de {@code ESPELHO_TOKEN_PATH} e renova o access token sob demanda.
 */
public class CredencialGoogle implements ProvedorTokenGoogle {

  private final EspelhoProperties props;
  private final ArmazenamentoTokenGoogle armazenamento;
  private UserCredentials credencial;

  public CredencialGoogle(EspelhoProperties props, ArmazenamentoTokenGoogle armazenamento) {
    this.props = props;
    this.armazenamento = armazenamento;
  }

  @Override
  public synchronized String obterAccessToken() {
    if (props.getClientId().isBlank() || props.getClientSecret().isBlank()) {
      throw new ErroEspelhoException(
          "Configure ESPELHO_CLIENT_ID e ESPELHO_CLIENT_SECRET antes de acessar o Google.");
    }
    if (credencial == null) {
      String refreshToken =
          armazenamento
              .lerRefreshToken()
              .orElseThrow(() ->
                  new ErroEspelhoException(
                      "Token OAuth não encontrado em "
                          + armazenamento.caminho()
                          + ". Execute '.\\dev.ps1 espelho-auth' primeiro."));
      credencial =
          UserCredentials.newBuilder()
              .setClientId(props.getClientId())
              .setClientSecret(props.getClientSecret())
              .setRefreshToken(refreshToken)
              .build();
    }
    try {
      credencial.refreshIfExpired();
      AccessToken token = credencial.getAccessToken();
      if (token == null || token.getTokenValue() == null || token.getTokenValue().isBlank()) {
        throw new ErroEspelhoException("Google não devolveu access token válido.");
      }
      return token.getTokenValue();
    } catch (IOException e) {
      throw new ErroEspelhoException("Falha ao renovar o token OAuth do Google.", e);
    }
  }
}
