package br.com.condominio.financeiro.comum;

/** Uma regra de negócio recusou um campo. A tela mostra a mensagem embaixo do campo. */
public class CampoInvalidoException extends RuntimeException {

  private final String campo;

  public CampoInvalidoException(String campo, String mensagem) {
    super(mensagem);
    this.campo = campo;
  }

  public String getCampo() {
    return campo;
  }
}
