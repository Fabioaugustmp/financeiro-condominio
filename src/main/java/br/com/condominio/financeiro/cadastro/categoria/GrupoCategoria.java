package br.com.condominio.financeiro.cadastro.categoria;

/** Grupos de categoria (ESPECIFICACAO, seção 2). */
public enum GrupoCategoria {
  ORDINARIA("Ordinária"),
  MANUTENCAO("Manutenção"),
  OBRA("Obra"),
  TRANSFERENCIA("Transferência");

  private final String rotulo;

  GrupoCategoria(String rotulo) {
    this.rotulo = rotulo;
  }

  public String getRotulo() {
    return rotulo;
  }
}
