package br.com.condominio.financeiro.despesa;

/** Tipo de comprovante anexado a uma despesa ou entrada (ESPECIFICACAO, seção 2). */
public enum TipoComprovante {
  NF("Nota fiscal"),
  BOLETO("Boleto"),
  COMPROVANTE_PAGAMENTO("Comprovante de pagamento"),
  CONTRATO("Contrato"),
  ATA("Ata"),
  OUTRO("Outro");

  private final String rotulo;

  TipoComprovante(String rotulo) {
    this.rotulo = rotulo;
  }

  public String getRotulo() {
    return rotulo;
  }
}
