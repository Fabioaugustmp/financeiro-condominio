package br.com.condominio.financeiro.despesa;

/** Origem do recurso usado para pagar a despesa (ESPECIFICACAO, seção 2). */
public enum OrigemRecurso {
  SALDO_EM_CONTA("Saldo em conta"),
  PREVISAO_ORCAMENTARIA("Previsão orçamentária"),
  FUNDO_RESERVA("Fundo de reserva");

  private final String rotulo;

  OrigemRecurso(String rotulo) {
    this.rotulo = rotulo;
  }

  public String getRotulo() {
    return rotulo;
  }
}
