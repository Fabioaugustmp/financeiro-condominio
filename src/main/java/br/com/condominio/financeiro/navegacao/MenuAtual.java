package br.com.condominio.financeiro.navegacao;

import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtual;
import org.springframework.stereotype.Component;

/**
 * Menu do usuário atual, lido pelo layout ({@code @menuAtual.visivel()}). Fica num bean, e não num
 * atributo de modelo, para valer também nas páginas de erro (403, 404), que não passam pelos
 * {@code @ModelAttribute} dos controllers.
 */
@Component("menuAtual")
public class MenuAtual {

  private final MenuNavegacao navegacao;
  private final UsuarioAtual usuarioAtual;

  MenuAtual(MenuNavegacao navegacao, UsuarioAtual usuarioAtual) {
    this.navegacao = navegacao;
    this.usuarioAtual = usuarioAtual;
  }

  public MenuVisivel visivel() {
    return navegacao.para(usuarioAtual.atual().map(Usuario::getPerfil).orElse(null));
  }
}
