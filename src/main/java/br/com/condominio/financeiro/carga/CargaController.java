package br.com.condominio.financeiro.carga;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Tela de administração da carga inicial (FIN-022), restrita a FINANCEIRO e ADMIN. */
@Controller
@RequestMapping("/admin/carga")
@PreAuthorize("hasAnyRole('FINANCEIRO', 'ADMIN')")
class CargaController {

  private final CargaService servico;

  CargaController(CargaService servico) {
    this.servico = servico;
  }

  @GetMapping
  String index(Model modelo) {
    modelo.addAttribute("importadores", servico.importadoresDisponiveis());
    modelo.addAttribute("menuAtivo", "carga");
    return "carga/index";
  }

  @PostMapping
  String executar(RedirectAttributes redirecionamento) {
    ResultadoCarga resultado = servico.executar();
    redirecionamento.addFlashAttribute("resultado", resultado);
    return "redirect:/admin/carga";
  }
}
