package br.com.condominio.financeiro.cadastro.contrato;

/** Situação do contrato. */
public enum SituacaoContrato {
  VIGENTE("Vigente"),
  ENCERRADO("Encerrado");

  private final String rotulo;

  SituacaoContrato(String rotulo) {
    this.rotulo = rotulo;
  }

  public String getRotulo() {
    return rotulo;
  }
}
