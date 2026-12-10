package br.com.condominio.financeiro.extrato;

import br.com.condominio.financeiro.comum.lista.Ordenacao;

/** Filtros da lista de importações de extrato (FIN-102). {@code busca} procura no arquivo. */
public record FiltroImportacoes(Long contaId, String busca) {

  /** Colunas ordenáveis. Padrão: importação mais recente primeiro. */
  public static final Ordenacao ORDENACAO =
      Ordenacao.decrescentePor("importado")
          .colunaDecrescente("importado", "Importado em", "importadoEm")
          .coluna("conta", "Conta", "conta.nome")
          .coluna("arquivo", "Arquivo", "arquivoNome")
          .colunaDecrescente("periodo", "Período", "dataFim", "dataInicio")
          .colunaDecrescente("lancamentos", "Lançamentos", "totalLancamentos")
          .desempate("id");
}
