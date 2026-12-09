package br.com.condominio.financeiro.usuario;

/** Perfis do sistema. Cada usuário tem um único perfil (ESPECIFICACAO, seção 1). */
public enum Perfil {
  LANCADOR("Lançador"),
  FINANCEIRO("Financeiro"),
  SINDICO("Síndico"),
  REVISOR("Revisor"),
  ADMIN("Administrador");

  private final String rotulo;

  Perfil(String rotulo) {
    this.rotulo = rotulo;
  }

  /** Nome do perfil para as telas. */
  public String getRotulo() {
    return rotulo;
  }
}
