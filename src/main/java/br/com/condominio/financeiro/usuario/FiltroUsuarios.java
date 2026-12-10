package br.com.condominio.financeiro.usuario;

import br.com.condominio.financeiro.comum.lista.Ordenacao;

/**
 * Filtros da lista de usuários (FIN-101). {@code situacao}: {@code ativos}, {@code inativos} ou
 * vazio. {@code busca} procura no nome e no e-mail.
 */
public record FiltroUsuarios(Perfil perfil, String situacao, String busca) {

  public static final String ATIVOS = "ativos";
  public static final String INATIVOS = "inativos";

  public static final Ordenacao ORDENACAO =
      Ordenacao.crescentePor("nome")
          .coluna("nome", "Nome", "nome")
          .coluna("email", "E-mail", "email")
          .coluna("perfil", "Perfil", "perfil")
          .coluna("situacao", "Situação", "ativo")
          .desempate("id");

  public String situacaoValida() {
    return ATIVOS.equals(situacao) || INATIVOS.equals(situacao) ? situacao : null;
  }
}
