package br.com.condominio.financeiro.entrada;

/** Forma de recebimento de uma entrada (ESPECIFICACAO, seção 2). */
public enum FormaRecebimento {
  PIX("Pix"),
  TED("TED");

  private final String rotulo;

  FormaRecebimento(String rotulo) {
    this.rotulo = rotulo;
  }

  public String getRotulo() {
    return rotulo;
  }
}
