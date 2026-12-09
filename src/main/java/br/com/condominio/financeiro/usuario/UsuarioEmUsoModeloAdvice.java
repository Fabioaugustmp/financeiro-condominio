package br.com.condominio.financeiro.usuario;

import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * Dados do cabeçalho (usuário em uso e, apenas no perfil {@code local}, a lista do seletor
 * provisório) para as telas internas.
 */
@ControllerAdvice
class UsuarioEmUsoModeloAdvice {

  private final ObjectProvider<UsuarioEmUsoService> seletorLocal;
  private final UsuarioAtual usuarioAtual;

  UsuarioEmUsoModeloAdvice(
      ObjectProvider<UsuarioEmUsoService> seletorLocal, UsuarioAtual usuarioAtual) {
    this.seletorLocal = seletorLocal;
    this.usuarioAtual = usuarioAtual;
  }

  @ModelAttribute("usuarioEmUso")
  Usuario usuarioEmUso() {
    return usuarioAtual.atual().orElse(null);
  }

  @ModelAttribute("usuariosSeletor")
  List<Usuario> usuariosSeletor() {
    UsuarioEmUsoService servico = seletorLocal.getIfAvailable();
    return servico == null ? List.of() : servico.listarAtivos();
  }
}
