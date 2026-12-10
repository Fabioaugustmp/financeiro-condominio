package br.com.condominio.financeiro.despesa;

import br.com.condominio.financeiro.comum.lista.Ordenacao;

/**
 * Filtros da fila "A pagar" (FIN-102). {@code apenasVencidas}: vencimento antes de hoje. {@code
 * busca} procura no código, no fornecedor, na descrição e no número da NF.
 */
public record FiltroAPagar(Long categoriaId, boolean apenasVencidas, String busca) {

  /** Colunas ordenáveis. Padrão: vencimento mais próximo primeiro (sem vencimento no fim). */
  public static final Ordenacao ORDENACAO =
      Ordenacao.crescentePor("vencimento")
          .coluna("vencimento", "Vencimento", "vencimento", "dataLancamento")
          .colunaDecrescente("valor", "Valor", "valorTotal")
          .coluna("fornecedor", "Fornecedor", "fornecedor.nome")
          .colunaDecrescente("competencia", "Competência", "competencia")
          .desempate("id");
}
