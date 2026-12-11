package br.com.condominio.financeiro.cadastro.contrato;

import br.com.condominio.financeiro.comum.lista.Ordenacao;

/** Filtros da lista de contratos (FIN-101). {@code busca} procura no objeto e no fornecedor. */
public record FiltroContratos(SituacaoContrato situacao, String busca) {

  public static final Ordenacao ORDENACAO =
      Ordenacao.crescentePor("objeto")
          .coluna("objeto", "Objeto", "objeto")
          .coluna("fornecedor", "Fornecedor", "fornecedor.nome")
          .colunaDecrescente("valor", "Valor mensal", "valorMensalReferencia")
          .coluna("situacao", "Situação", "situacao")
          .desempate("id");
}
