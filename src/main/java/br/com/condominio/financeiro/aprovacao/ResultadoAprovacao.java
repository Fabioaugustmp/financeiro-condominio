package br.com.condominio.financeiro.aprovacao;

import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.StatusDespesa;

/** Retorno de {@link AprovacaoService#aprovar(Long)} com o progresso da alçada (FIN-040). */
public record ResultadoAprovacao(
    Despesa despesa, Aprovacao aprovacao, int aprovacoesObtidas, int aprovacoesExigidas) {

  public boolean totalmenteAprovada() {
    return despesa.getStatus() == StatusDespesa.APROVADA;
  }
}
