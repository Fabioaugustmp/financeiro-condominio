package br.com.condominio.financeiro.usuario;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.servlet.HandlerInterceptor;

/** Sem usuário escolhido, as telas internas levam para /escolher-usuario. */
public class UsuarioEmUsoInterceptor implements HandlerInterceptor {

  private final UsuarioAtual usuarioAtual;

  public UsuarioEmUsoInterceptor(UsuarioAtual usuarioAtual) {
    this.usuarioAtual = usuarioAtual;
  }

  @Override
  public boolean preHandle(
      HttpServletRequest requisicao, HttpServletResponse resposta, Object manipulador)
      throws Exception {
    if (usuarioAtual.atual().isPresent()) {
      return true;
    }
    resposta.sendRedirect(requisicao.getContextPath() + "/escolher-usuario");
    return false;
  }
}
