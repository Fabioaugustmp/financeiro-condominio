package br.com.condominio.financeiro.entrada;

import br.com.condominio.financeiro.comum.lista.Ordenacao;
import java.time.LocalDate;

/**
 * Filtros da lista de entradas (FIN-102). {@code busca} procura no código, no pagante e na
 * descrição.
 */
public record FiltroEntradas(
    LocalDate competencia, Long contaId, OrigemEntrada origem, String busca) {

  /** Colunas ordenáveis. Padrão: entrada mais recente primeiro. */
  public static final Ordenacao ORDENACAO =
      Ordenacao.decrescentePor("data")
          .colunaDecrescente("data", "Data", "data")
          .colunaDecrescente("valor", "Valor", "valor")
          .coluna("pagante", "Pagante", "pagante")
          .coluna("codigo", "Código", "codigo")
          .colunaDecrescente("competencia", "Competência", "competencia", "data")
          .desempate("id");
}
