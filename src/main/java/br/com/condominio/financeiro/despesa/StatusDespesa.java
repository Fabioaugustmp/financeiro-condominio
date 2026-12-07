package br.com.condominio.financeiro.despesa;

/** Ciclo de vida de uma despesa (ESPECIFICACAO, seção 2; FIN-030 adiciona RASCUNHO). */
public enum StatusDespesa {
  RASCUNHO("Rascunho"),
  LANCADA("Lançada"),
  APROVADA("Aprovada"),
  PAGA("Paga"),
  CONCILIADA("Conciliada"),
  RECUSADA("Recusada"),
  CANCELADA("Cancelada"),
  MIGRADA("Migrada");

  private final String rotulo;

  StatusDespesa(String rotulo) {
    this.rotulo = rotulo;
  }

  public String getRotulo() {
    return rotulo;
  }
}
