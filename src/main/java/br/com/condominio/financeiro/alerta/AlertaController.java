package br.com.condominio.financeiro.alerta;

import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.usuario.Acao;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Telas de visualização e resposta de alertas (FIN-034). */
@Controller
@RequestMapping("/alertas")
class AlertaController {

  private final AlertaService servico;
  private final VerificadorPerfil verificador;

  AlertaController(AlertaService servico, VerificadorPerfil verificador) {
    this.servico = servico;
    this.verificador = verificador;
  }

  @GetMapping
  String lista(
      @RequestParam(name = "pendentes", defaultValue = "false") boolean apenasPendentes,
      Model modelo) {
    modelo.addAttribute("alertas", servico.listar(apenasPendentes));
    modelo.addAttribute("apenasPendentes", apenasPendentes);
    modelo.addAttribute("podeResponder", verificador.pode(Acao.RESPONDER_ALERTA));
    modelo.addAttribute("menuAtivo", "alertas");
    return "alertas/lista";
  }

  @GetMapping("/{id}/responder")
  String telaResponder(@PathVariable Long id, Model modelo) {
    verificador.exigirAcao(Acao.RESPONDER_ALERTA);
    Alerta alerta = servico.buscar(id);
    return renderizarResponder(modelo, alerta, alerta.getResposta(), null);
  }

  @PostMapping("/{id}/responder")
  String responder(
      @PathVariable Long id,
      @RequestParam(required = false) String resposta,
      Model modelo,
      RedirectAttributes redirecionamento) {
    try {
      servico.responder(id, resposta);
    } catch (CampoInvalidoException e) {
      Alerta alerta = servico.buscar(id);
      return renderizarResponder(modelo, alerta, resposta, e.getMessage());
    }
    redirecionamento.addFlashAttribute("mensagem", "Resposta registrada.");
    return "redirect:/alertas";
  }

  private String renderizarResponder(
      Model modelo, Alerta alerta, String resposta, String erroResposta) {
    modelo.addAttribute("alerta", alerta);
    modelo.addAttribute("resposta", resposta);
    modelo.addAttribute("erroResposta", erroResposta);
    modelo.addAttribute("menuAtivo", "alertas");
    return "alertas/responder";
  }
}
