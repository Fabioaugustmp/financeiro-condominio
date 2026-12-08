package br.com.condominio.financeiro.aprovacao;

import br.com.condominio.financeiro.comum.CampoInvalidoException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Fila "A aprovar" para FINANCEIRO e SÍNDICO com filtros HTMX (FIN-041). */
@Controller
@RequestMapping("/a-aprovar")
class FilaAprovacaoController {

  private final AprovacaoService servico;

  FilaAprovacaoController(AprovacaoService servico) {
    this.servico = servico;
  }

  @GetMapping
  String fila(
      @RequestParam(defaultValue = "todas") String filtro,
      @RequestHeader(name = "HX-Request", required = false) String htmx,
      Model modelo) {
    FiltroFilaAprovacao filtroAtivo = FiltroFilaAprovacao.de(filtro);
    modelo.addAttribute("itens", servico.listarFila(filtroAtivo));
    modelo.addAttribute("filtroAtivo", filtroAtivo);
    modelo.addAttribute("filtros", FiltroFilaAprovacao.values());
    if (htmx != null) {
      return "aprovacao/fila :: lista";
    }
    modelo.addAttribute("menuAtivo", "a-aprovar");
    return "aprovacao/fila";
  }

  @PostMapping("/{id}/aprovar")
  String aprovar(
      @PathVariable Long id,
      @RequestParam(defaultValue = "todas") String filtro,
      RedirectAttributes redirecionamento) {
    try {
      ResultadoAprovacao res = servico.aprovar(id);
      String msg =
          res.totalmenteAprovada()
              ? "Despesa " + res.despesa().getCodigo() + " aprovada."
              : "1ª aprovação registrada para "
                  + res.despesa().getCodigo()
                  + " ("
                  + res.aprovacoesObtidas()
                  + " de "
                  + res.aprovacoesExigidas()
                  + ").";
      redirecionamento.addFlashAttribute("mensagem", msg);
    } catch (CampoInvalidoException e) {
      redirecionamento.addFlashAttribute("erro", e.getMessage());
    }
    return "redirect:/a-aprovar?filtro=" + FiltroFilaAprovacao.de(filtro).getCodigo();
  }

  @PostMapping("/{id}/recusar")
  String recusar(
      @PathVariable Long id,
      @RequestParam(required = false) String motivo,
      @RequestParam(defaultValue = "todas") String filtro,
      RedirectAttributes redirecionamento) {
    try {
      Aprovacao recusa = servico.recusar(id, motivo);
      redirecionamento.addFlashAttribute(
          "mensagem", "Despesa " + recusa.getDespesa().getCodigo() + " recusada.");
    } catch (CampoInvalidoException e) {
      redirecionamento.addFlashAttribute("erro", e.getMessage());
    }
    return "redirect:/a-aprovar?filtro=" + FiltroFilaAprovacao.de(filtro).getCodigo();
  }
}
