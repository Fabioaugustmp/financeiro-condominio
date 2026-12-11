package br.com.condominio.financeiro.entrada;

import br.com.condominio.financeiro.comum.lista.Ordenacao;
import java.time.LocalDate;

/**
 * Filtros da lista de transferências internas (FIN-102). {@code contaId} vale para origem ou
 * destino. {@code busca} procura no código e no motivo.
 */
public record FiltroTransferencias(LocalDate competencia, Long contaId, String busca) {

  /** Colunas ordenáveis. Padrão: transferência mais recente primeiro. */
  public static final Ordenacao ORDENACAO =
      Ordenacao.decrescentePor("data")
          .colunaDecrescente("data", "Data", "data")
          .coluna("codigo", "Código", "codigo")
          .colunaDecrescente("valor", "Valor líquido", "valor")
          .colunaDecrescente("tarifa", "Tarifa", "tarifa")
          .desempate("id");
}
