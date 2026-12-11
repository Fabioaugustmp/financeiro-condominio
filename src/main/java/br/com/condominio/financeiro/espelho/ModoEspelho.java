package br.com.condominio.financeiro.espelho;

/** Modo de operação do espelho na planilha Google FinRPP (FIN-081). */
public enum ModoEspelho {
  DESLIGADO("Desligado"),
  SIMULACAO("Simulação, sem escrever na planilha"),
  ATIVO("Ativo");

  private final String rotulo;

  ModoEspelho(String rotulo) {
    this.rotulo = rotulo;
  }

  /** Texto do modo na tela do espelho (FIN-097). */
  public String getRotulo() {
    return rotulo;
  }
}
