package br.com.condominio.financeiro.espelho;

/** Falha de configuração, autenticação ou comunicação com Google Sheets / Drive (FIN-081). */
public class ErroEspelhoException extends RuntimeException {

  public ErroEspelhoException(String mensagem) {
    super(mensagem);
  }

  public ErroEspelhoException(String mensagem, Throwable causa) {
    super(mensagem, causa);
  }
}
