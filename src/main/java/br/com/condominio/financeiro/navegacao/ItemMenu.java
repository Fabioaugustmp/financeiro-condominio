package br.com.condominio.financeiro.navegacao;

import java.util.Set;

/**
 * Um link do menu. {@code rotuloCurto} aparece na barra do celular, onde cabem poucas letras.
 * {@code chavesAtivas} são os valores de {@code menuAtivo} (definidos pelos controllers) que marcam
 * este item como a página atual.
 */
public record ItemMenu(
    String rotulo, String rotuloCurto, String caminho, Set<String> chavesAtivas) {

  static ItemMenu de(String rotulo, String caminho, String... chavesAtivas) {
    return new ItemMenu(rotulo, rotulo, caminho, Set.of(chavesAtivas));
  }

  ItemMenu curto(String novoRotuloCurto) {
    return new ItemMenu(rotulo, novoRotuloCurto, caminho, chavesAtivas);
  }

  public boolean ativo(String menuAtivo) {
    return menuAtivo != null && chavesAtivas.contains(menuAtivo);
  }
}
