package br.com.condominio.financeiro.despesa;

/** Classificação do gasto quanto à recorrência (ESPECIFICACAO, seção 2). */
public enum TipoGasto {
  FIXO("Fixo"),
  EVENTUAL("Eventual");

  private final String rotulo;

  TipoGasto(String rotulo) {
    this.rotulo = rotulo;
  }

  public String getRotulo() {
    return rotulo;
  }
}
