package br.com.condominio.financeiro.extrato;

/** Método pelo qual o lançamento bancário foi conciliado (ESPECIFICACAO, seção 2). */
public enum MetodoConciliacao {
  AUTOMATICO("Automático"),
  MANUAL("Manual");

  private final String rotulo;

  MetodoConciliacao(String rotulo) {
    this.rotulo = rotulo;
  }

  public String getRotulo() {
    return rotulo;
  }
}
