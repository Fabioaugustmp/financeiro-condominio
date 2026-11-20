package br.com.condominio.financeiro.cadastro.fornecedor;

/**
 * Tipo do fornecedor (ESPECIFICACAO, seção 2). MORADOR aparece como "Reembolso a morador" no
 * painel.
 */
public enum TipoFornecedor {
  PJ("Pessoa jurídica"),
  PF("Pessoa física"),
  MORADOR("Morador"),
  INTERNO("Interno");

  private final String rotulo;

  TipoFornecedor(String rotulo) {
    this.rotulo = rotulo;
  }

  public String getRotulo() {
    return rotulo;
  }
}
