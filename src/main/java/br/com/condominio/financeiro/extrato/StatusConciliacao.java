package br.com.condominio.financeiro.extrato;

/** Situação de conciliação de um lançamento de extrato bancário (ESPECIFICACAO, seção 2). */
public enum StatusConciliacao {
  PENDENTE("Pendente"),
  CONCILIADO("Conciliado"),
  AMBIGUO("Ambíguo"),
  SEM_CORRESPONDENTE("Sem correspondente"),
  IGNORADO("Ignorado");

  private final String rotulo;

  StatusConciliacao(String rotulo) {
    this.rotulo = rotulo;
  }

  public String getRotulo() {
    return rotulo;
  }
}
