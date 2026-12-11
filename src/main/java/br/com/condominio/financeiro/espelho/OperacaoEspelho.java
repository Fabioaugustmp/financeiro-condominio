package br.com.condominio.financeiro.espelho;

/** Operação solicitada na planilha espelho (FIN-083). */
public enum OperacaoEspelho {
  CRIAR("Criar"),
  ATUALIZAR("Atualizar");

  private final String rotulo;

  OperacaoEspelho(String rotulo) {
    this.rotulo = rotulo;
  }

  /** Texto da operação na fila do espelho (FIN-097). */
  public String getRotulo() {
    return rotulo;
  }
}
