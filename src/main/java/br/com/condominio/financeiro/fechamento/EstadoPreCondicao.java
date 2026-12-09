package br.com.condominio.financeiro.fechamento;

/** Estado de cada pré-condição do checklist de fechamento mensal (FIN-055). */
public enum EstadoPreCondicao {
  OK("OK"),
  PENDENTE("Pendente"),
  ERRO("Erro");

  private final String rotulo;

  EstadoPreCondicao(String rotulo) {
    this.rotulo = rotulo;
  }

  public String getRotulo() {
    return rotulo;
  }
}
