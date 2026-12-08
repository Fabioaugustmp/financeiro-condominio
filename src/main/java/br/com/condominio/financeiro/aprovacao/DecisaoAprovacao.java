package br.com.condominio.financeiro.aprovacao;

/** Decisão registrada em uma aprovação de despesa (ESPECIFICACAO, seção 2). */
public enum DecisaoAprovacao {
  APROVADA("Aprovada"),
  RECUSADA("Recusada");

  private final String rotulo;

  DecisaoAprovacao(String rotulo) {
    this.rotulo = rotulo;
  }

  public String getRotulo() {
    return rotulo;
  }
}
