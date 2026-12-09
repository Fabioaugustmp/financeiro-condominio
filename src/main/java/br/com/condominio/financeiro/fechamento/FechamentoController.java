package br.com.condominio.financeiro.fechamento;

import br.com.condominio.financeiro.comum.AcessoNegadoException;
import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.usuario.Acao;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import java.time.Clock;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Tela de fechamento mensal para {@code FINANCEIRO} e {@code REVISOR} (FIN-059): checklist visual,
 * saldos por conta, ações Fechar e Assinar, e histórico de meses fechados.
 */
@Controller
@RequestMapping("/fechamento")
class FechamentoController {

  private final FechamentoService fechamentoService;
  private final ChecklistFechamentoService checklistService;
  private final VerificadorPerfil verificador;
  private final Clock clock;

  FechamentoController(
      FechamentoService fechamentoService,
      ChecklistFechamentoService checklistService,
      VerificadorPerfil verificador,
      Clock clock) {
    this.fechamentoService = fechamentoService;
    this.checklistService = checklistService;
    this.verificador = verificador;
    this.clock = clock;
  }

  @GetMapping
  String index(@RequestParam(required = false) String mes, Model modelo) {
    exigirAcessoTela();
    YearMonth competencia = resolverMes(mes);
    ChecklistFechamento checklist = checklistService.avaliar(competencia);
    Fechamento fechamento = fechamentoService.buscarPorMes(competencia).orElse(null);

    modelo.addAttribute("mes", competencia);
    modelo.addAttribute("mesIso", competencia.toString());
    modelo.addAttribute("checklist", checklist);
    modelo.addAttribute("fechamento", fechamento);
    modelo.addAttribute("anteriores", fechamentoService.listarTodos());
    modelo.addAttribute("podeFechar", verificador.pode(Acao.FECHAR_MES));
    modelo.addAttribute("podeAssinar", verificador.pode(Acao.ASSINAR_FECHAMENTO));
    modelo.addAttribute("menuAtivo", "fechamento");
    return "fechamento/index";
  }

  @PostMapping("/fechar")
  String fechar(
      @RequestParam String mes,
      @RequestParam(required = false) String observacoes,
      RedirectAttributes redirecionamento) {
    YearMonth competencia = resolverMes(mes);
    try {
      fechamentoService.fechar(competencia, observacoes);
      redirecionamento.addFlashAttribute(
          "mensagem", "Mês " + competencia + " fechado. Aguardando assinatura do revisor.");
    } catch (CampoInvalidoException e) {
      redirecionamento.addFlashAttribute("erro", e.getMessage());
    }
    return "redirect:/fechamento?mes=" + competencia;
  }

  @PostMapping("/assinar")
  String assinar(
      @RequestParam String mes,
      @RequestParam(required = false) String observacoes,
      RedirectAttributes redirecionamento) {
    YearMonth competencia = resolverMes(mes);
    try {
      fechamentoService.assinar(competencia, observacoes);
      redirecionamento.addFlashAttribute(
          "mensagem", "Fechamento de " + competencia + " assinado e liberado ao painel público.");
    } catch (CampoInvalidoException e) {
      redirecionamento.addFlashAttribute("erro", e.getMessage());
    }
    return "redirect:/fechamento?mes=" + competencia;
  }

  private void exigirAcessoTela() {
    if (!verificador.pode(Acao.FECHAR_MES) && !verificador.pode(Acao.ASSINAR_FECHAMENTO)) {
      throw new AcessoNegadoException();
    }
  }

  private YearMonth resolverMes(String mes) {
    if (mes == null || mes.isBlank()) {
      return YearMonth.now(clock).minusMonths(1);
    }
    try {
      return YearMonth.parse(mes.trim());
    } catch (DateTimeParseException e) {
      return YearMonth.now(clock).minusMonths(1);
    }
  }
}
