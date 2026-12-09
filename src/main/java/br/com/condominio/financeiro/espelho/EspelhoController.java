package br.com.condominio.financeiro.espelho;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Tela do espelho na planilha Google FinRPP para FINANCEIRO e ADMIN (FIN-089). */
@Controller
@RequestMapping("/espelho")
@PreAuthorize("hasAnyRole('FINANCEIRO', 'ADMIN')")
class EspelhoController {

  private final EspelhoPainelService servico;

  EspelhoController(EspelhoPainelService servico) {
    this.servico = servico;
  }

  @GetMapping
  String index(Model modelo) {
    modelo.addAttribute("painel", servico.painel());
    modelo.addAttribute("menuAtivo", "espelho");
    return "espelho/index";
  }

  @PostMapping("/{id}/reenviar")
  String reenviar(@PathVariable Long id, RedirectAttributes redirecionamento) {
    EspelhoEvento atualizado = servico.reenviar(id);
    if (atualizado.getStatus() == StatusEspelhoEvento.ENVIADO) {
      redirecionamento.addFlashAttribute(
          "mensagem", "Evento " + atualizado.getFinId() + " reenviado com sucesso.");
    } else if (atualizado.getStatus() == StatusEspelhoEvento.PENDENTE) {
      redirecionamento.addFlashAttribute(
          "mensagem",
          "Evento " + atualizado.getFinId() + " recolocado na fila (espelho em modo desligado).");
    } else {
      redirecionamento.addFlashAttribute(
          "erro",
          "Reenvio de "
              + atualizado.getFinId()
              + " não concluído ("
              + atualizado.getStatus()
              + "): "
              + atualizado.getUltimoErro());
    }
    return "redirect:/espelho";
  }

  @PostMapping("/conferir")
  String conferir(RedirectAttributes redirecionamento) {
    ResultadoConferenciaEspelho res = servico.conferirAgora();
    if (res.semProblemas()) {
      redirecionamento.addFlashAttribute("mensagem", "Conferência concluída sem divergências.");
    } else {
      redirecionamento.addFlashAttribute(
          "erro",
          "Conferência encontrou "
              + res.divergencias().size()
              + " divergência(s), "
              + res.eventosComProblema().size()
              + " evento(s) com problema e "
              + res.linhasSemFinId().size()
              + " linha(s) sem fin_id.");
    }
    return "redirect:/espelho";
  }
}
