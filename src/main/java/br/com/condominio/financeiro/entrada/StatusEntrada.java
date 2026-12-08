package br.com.condominio.financeiro.entrada;

/** Ciclo de vida de uma entrada (ESPECIFICACAO, seção 2). */
public enum StatusEntrada {
  LANCADA("Lançada"),
  CONCILIADA("Conciliada");

  private final String rotulo;

  StatusEntrada(String rotulo) {
    this.rotulo = rotulo;
  }

  public String getRotulo() {
    return rotulo;
  }
}
