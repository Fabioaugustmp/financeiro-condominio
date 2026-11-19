package br.com.condominio.financeiro.usuario;

import java.util.List;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Dados do cabeçalho (usuário em uso e lista do seletor) para todas as telas. */
@ControllerAdvice
class UsuarioEmUsoModeloAdvice {

  private final UsuarioEmUsoService servico;
  private final UsuarioAtual usuarioAtual;

  UsuarioEmUsoModeloAdvice(UsuarioEmUsoService servico, UsuarioAtual usuarioAtual) {
    this.servico = servico;
    this.usuarioAtual = usuarioAtual;
  }

  @ModelAttribute("usuarioEmUso")
  Usuario usuarioEmUso() {
    return usuarioAtual.atual().orElse(null);
  }

  @ModelAttribute("usuariosSeletor")
  List<Usuario> usuariosSeletor() {
    return servico.listarAtivos();
  }
}
