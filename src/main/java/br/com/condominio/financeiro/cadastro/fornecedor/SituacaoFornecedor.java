package br.com.condominio.financeiro.cadastro.fornecedor;

/** Situação do fornecedor. Fornecedor pendente não pode ser aprovado em despesa (FIN-040). */
public enum SituacaoFornecedor {
  PENDENTE("Pendente"),
  ATIVO("Ativo"),
  INATIVO("Inativo");

  private final String rotulo;

  SituacaoFornecedor(String rotulo) {
    this.rotulo = rotulo;
  }

  public String getRotulo() {
    return rotulo;
  }
}
