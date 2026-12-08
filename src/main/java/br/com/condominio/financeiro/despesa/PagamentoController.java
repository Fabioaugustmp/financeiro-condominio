package br.com.condominio.financeiro.despesa;

import br.com.condominio.financeiro.armazenamento.ArquivoEnviado;
import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.despesa.regras.ValidacaoDespesaException;
import java.io.IOException;
import java.time.Clock;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Tela "A pagar" e ação de marcar despesa aprovada como paga (LANCADOR; FIN-043). */
@Controller
@RequestMapping("/a-pagar")
class PagamentoController {

  private final DespesaService servico;
  private final Clock clock;

  PagamentoController(DespesaService servico, Clock clock) {
    this.servico = servico;
    this.clock = clock;
  }

  @GetMapping
  String lista(Model modelo) {
    modelo.addAttribute("despesas", servico.listarAPagar());
    modelo.addAttribute("contas", servico.listarContasParaPagamento());
    modelo.addAttribute("hoje", LocalDate.now(clock));
    modelo.addAttribute("menuAtivo", "a-pagar");
    return "despesas/a-pagar";
  }

  @PostMapping("/{id}/pagar")
  String pagar(
      @PathVariable Long id,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
          LocalDate dataPagamento,
      @RequestParam(required = false) Long contaId,
      @RequestParam(name = "comprovante", required = false) MultipartFile comprovante,
      RedirectAttributes redirecionamento)
      throws IOException {
    ArquivoEnviado arquivo = null;
    if (comprovante != null && !comprovante.isEmpty()) {
      arquivo = new ArquivoEnviado(comprovante.getOriginalFilename(), comprovante.getBytes());
    }
    try {
      Despesa paga = servico.marcarComoPaga(id, dataPagamento, contaId, arquivo);
      redirecionamento.addFlashAttribute(
          "mensagem", "Despesa " + paga.getCodigo() + " marcada como paga.");
    } catch (CampoInvalidoException e) {
      redirecionamento.addFlashAttribute("erro", e.getMessage());
    } catch (ValidacaoDespesaException e) {
      String msg = e.getViolacoes().isEmpty() ? e.getMessage() : e.getViolacoes().get(0).mensagem();
      redirecionamento.addFlashAttribute("erro", msg);
    }
    return "redirect:/a-pagar";
  }
}
