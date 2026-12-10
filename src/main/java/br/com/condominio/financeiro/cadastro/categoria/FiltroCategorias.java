package br.com.condominio.financeiro.cadastro.categoria;

import br.com.condominio.financeiro.comum.lista.Ordenacao;

/**
 * Filtros da lista de categorias (FIN-101). {@code situacao}: {@code ativas}, {@code inativas} ou
 * vazio. {@code busca} procura no nome.
 */
public record FiltroCategorias(GrupoCategoria grupo, String situacao, String busca) {

  public static final String ATIVAS = "ativas";
  public static final String INATIVAS = "inativas";

  public static final Ordenacao ORDENACAO =
      Ordenacao.crescentePor("nome")
          .coluna("nome", "Nome", "nome")
          .coluna("grupo", "Grupo", "grupo")
          .coluna("fundo", "Fundo de reserva", "permiteFundoReserva")
          .coluna("situacao", "Situação", "ativa")
          .desempate("id");

  public String situacaoValida() {
    return ATIVAS.equals(situacao) || INATIVAS.equals(situacao) ? situacao : null;
  }
}
