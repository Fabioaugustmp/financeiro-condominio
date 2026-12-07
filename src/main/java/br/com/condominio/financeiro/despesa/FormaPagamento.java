package br.com.condominio.financeiro.despesa;

/** Forma de pagamento da despesa (ESPECIFICACAO, seção 2). */
public enum FormaPagamento {
  PIX("Pix"),
  BOLETO("Boleto"),
  TED("TED"),
  DEBITO_AUTOMATICO("Débito automático"),
  CAIXA_PEQUENO("Caixa pequeno");

  private final String rotulo;

  FormaPagamento(String rotulo) {
    this.rotulo = rotulo;
  }

  public String getRotulo() {
    return rotulo;
  }
}
