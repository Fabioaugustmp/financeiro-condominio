package br.com.condominio.financeiro.cadastro.conta;

import br.com.condominio.financeiro.comum.lista.Ordenacao;

/** Filtros da lista de contas (FIN-101). {@code busca} procura no nome, no banco e no número. */
public record FiltroContas(TipoConta tipo, String busca) {

  public static final Ordenacao ORDENACAO =
      Ordenacao.crescentePor("nome")
          .coluna("nome", "Nome", "nome")
          .coluna("tipo", "Tipo", "tipo")
          .colunaDecrescente("saldo", "Saldo inicial", "saldoInicial")
          .desempate("id");
}
