package br.com.condominio.financeiro.entrada;

/**
 * Origem de uma entrada (ESPECIFICACAO, seção 2). {@link #GARANTIDORA_ADIANTAMENTO} representa
 * dívida e nunca deve ser somado como receita.
 */
public enum OrigemEntrada {
  GARANTIDORA_REPASSE("Repasse da garantidora", false),
  GARANTIDORA_ADIANTAMENTO("Adiantamento da garantidora (dívida)", true),
  RESERVA_AREA_COMUM("Reserva de área comum", false),
  PATROCINIO("Patrocínio", false),
  ENERGIA_MINIMERCADO("Energia minimercado", false),
  JUDICIAL("Judicial", false),
  REEMBOLSO_COMPRA("Reembolso de compra", false),
  TRANSFERENCIA_INTERNA("Transferência interna", false),
  OUTROS("Outros", false);

  private final String rotulo;
  private final boolean divida;

  OrigemEntrada(String rotulo, boolean divida) {
    this.rotulo = rotulo;
    this.divida = divida;
  }

  public String getRotulo() {
    return rotulo;
  }

  public boolean isDivida() {
    return divida;
  }
}
