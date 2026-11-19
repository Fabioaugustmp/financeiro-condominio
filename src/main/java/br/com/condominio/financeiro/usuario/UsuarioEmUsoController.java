package br.com.condominio.financeiro.usuario;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Tela e ação do seletor de usuário (provisório, até o login da fase 7). */
@Controller
class UsuarioEmUsoController {

  private final UsuarioEmUsoService servico;

  UsuarioEmUsoController(UsuarioEmUsoService servico) {
    this.servico = servico;
  }

  @GetMapping("/escolher-usuario")
  String escolher(Model modelo) {
    return "usuario/escolher";
  }

  @PostMapping("/usuario-em-uso")
  String usar(@RequestParam Long usuarioId, RedirectAttributes redirecionamento) {
    try {
      servico.escolher(usuarioId);
      return "redirect:/";
    } catch (UsuarioIndisponivelException e) {
      redirecionamento.addFlashAttribute("erro", "Escolha um usuário ativo da lista.");
      return "redirect:/escolher-usuario";
    }
  }
}
