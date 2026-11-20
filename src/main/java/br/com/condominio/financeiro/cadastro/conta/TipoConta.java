package br.com.condominio.financeiro.cadastro.conta;

/** Tipos de conta (ESPECIFICACAO, seção 2). */
public enum TipoConta {
  CORRENTE("Conta corrente"),
  APLICACAO_FUNDO_RESERVA("Aplicação do fundo de reserva"),
  CARTEIRA_DIGITAL("Carteira digital");

  private final String rotulo;

  TipoConta(String rotulo) {
    this.rotulo = rotulo;
  }

  public String getRotulo() {
    return rotulo;
  }
}
