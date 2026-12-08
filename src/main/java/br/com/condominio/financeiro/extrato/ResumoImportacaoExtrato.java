package br.com.condominio.financeiro.extrato;

/** Resultado de uma importação de arquivo OFX (FIN-050). */
public record ResumoImportacaoExtrato(
    ImportacaoExtrato importacao, int totalLancamentos, int novosLancamentos, int duplicados) {

  public String mensagemResumo() {
    return totalLancamentos + " lançamentos, " + novosLancamentos + " novos";
  }
}
