package br.com.condominio.financeiro.navegacao;

import java.util.List;

/**
 * O que o usuário atual vê na navegação: grupos do menu lateral, atalhos da barra do celular e os
 * links da página Cadastros.
 */
public record MenuVisivel(
    List<GrupoMenu> grupos,
    List<ItemMenu> atalhos,
    List<ItemMenu> cadastros,
    List<ItemMenu> administracao) {

  /** Na barra do celular, "Mais" fica marcado quando a página atual não é um dos atalhos. */
  public boolean atalhoAtivo(String menuAtivo) {
    return atalhos.stream().anyMatch(item -> item.ativo(menuAtivo));
  }

  static final MenuVisivel VAZIO = new MenuVisivel(List.of(), List.of(), List.of(), List.of());
}
