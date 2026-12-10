package br.com.condominio.financeiro.cadastro.fornecedor;

import br.com.condominio.financeiro.comum.lista.Ordenacao;

/**
 * Filtros da lista de fornecedores (FIN-101). {@code busca} procura no nome, nas grafias antigas da
 * planilha e no CPF/CNPJ (com ou sem pontuação).
 */
public record FiltroFornecedores(
    boolean semDocumento, TipoFornecedor tipo, SituacaoFornecedor situacao, String busca) {

  public static final Ordenacao ORDENACAO =
      Ordenacao.crescentePor("nome")
          .coluna("nome", "Nome", "nome")
          .coluna("documento", "CPF ou CNPJ", "documento")
          .coluna("tipo", "Tipo", "tipo")
          .coluna("situacao", "Situação", "situacao")
          .desempate("id");
}
