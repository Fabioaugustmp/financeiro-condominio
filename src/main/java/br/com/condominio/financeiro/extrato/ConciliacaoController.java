package br.com.condominio.financeiro.extrato;

import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.despesa.Despesa;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Tela de conciliação bancária: resumo, sem lançamento, ambíguos e conciliados (FIN-052). */
@Controller
@RequestMapping("/conciliacao")
class ConciliacaoController {

  private final ConciliacaoService servico;

  ConciliacaoController(ConciliacaoService servico) {
    this.servico = servico;
  }

  @GetMapping
  String tela(@RequestParam(required = false) Long contaId, Model modelo) {
    PainelConciliacao painel = servico.painel(contaId);
    modelo.addAttribute("painel", painel);
    modelo.addAttribute("menuAtivo", "conciliacao");
    return "extrato/conciliacao";
  }

  @PostMapping("/automatica")
  String conciliarAutomaticamente(
      @RequestParam(required = false) Long contaId, RedirectAttributes redirecionamento) {
    ResumoConciliacao resumo = servico.conciliarAutomaticamente(contaId);
    redirecionamento.addFlashAttribute(
        "mensagem",
        "Conciliação executada: "
            + resumo.conciliados()
            + " conciliados, "
            + resumo.ambiguos()
            + " ambíguos, "
            + resumo.semCorrespondente()
            + " sem lançamento.");
    return redirecionar(contaId);
  }

  @PostMapping("/{lancamentoId}/vincular-despesa")
  String vincularDespesa(
      @PathVariable Long lancamentoId,
      @RequestParam Long despesaId,
      @RequestParam(required = false) String motivo,
      @RequestParam(required = false) Long contaId,
      RedirectAttributes redirecionamento) {
    try {
      LancamentoExtrato conciliado = servico.vincularDespesaManual(lancamentoId, despesaId, motivo);
      redirecionamento.addFlashAttribute(
          "mensagem",
          "Lançamento vinculado manualmente à despesa "
              + conciliado.getDespesa().getCodigo()
              + ".");
    } catch (CampoInvalidoException e) {
      redirecionamento.addFlashAttribute("erro", e.getMessage());
    }
    return redirecionar(contaId);
  }

  @PostMapping("/{lancamentoId}/vincular-entrada")
  String vincularEntrada(
      @PathVariable Long lancamentoId,
      @RequestParam Long entradaId,
      @RequestParam(required = false) String motivo,
      @RequestParam(required = false) Long contaId,
      RedirectAttributes redirecionamento) {
    try {
      LancamentoExtrato conciliado = servico.vincularEntradaManual(lancamentoId, entradaId, motivo);
      redirecionamento.addFlashAttribute(
          "mensagem",
          "Lançamento vinculado manualmente à entrada "
              + conciliado.getEntrada().getCodigo()
              + ".");
    } catch (CampoInvalidoException e) {
      redirecionamento.addFlashAttribute("erro", e.getMessage());
    }
    return redirecionar(contaId);
  }

  @PostMapping("/{lancamentoId}/vincular-transferencia")
  String vincularTransferencia(
      @PathVariable Long lancamentoId,
      @RequestParam Long transferenciaId,
      @RequestParam(required = false) String motivo,
      @RequestParam(required = false) Long contaId,
      RedirectAttributes redirecionamento) {
    try {
      LancamentoExtrato conciliado =
          servico.vincularTransferenciaManual(lancamentoId, transferenciaId, motivo);
      redirecionamento.addFlashAttribute(
          "mensagem",
          "Lançamento vinculado manualmente à transferência "
              + conciliado.getTransferencia().getCodigo()
              + ".");
    } catch (CampoInvalidoException e) {
      redirecionamento.addFlashAttribute("erro", e.getMessage());
    }
    return redirecionar(contaId);
  }

  @PostMapping("/{lancamentoId}/gerar-tarifa")
  String gerarTarifa(
      @PathVariable Long lancamentoId,
      @RequestParam(required = false) Long contaId,
      RedirectAttributes redirecionamento) {
    try {
      Despesa gerada = servico.gerarDespesaTarifa(lancamentoId);
      redirecionamento.addFlashAttribute(
          "mensagem",
          "Tarifa " + gerada.getCodigo() + " lançada em Tarifas bancárias e conciliada.");
    } catch (CampoInvalidoException e) {
      redirecionamento.addFlashAttribute("erro", e.getMessage());
    }
    return redirecionar(contaId);
  }

  @PostMapping("/{lancamentoId}/ignorar")
  String ignorar(
      @PathVariable Long lancamentoId,
      @RequestParam(required = false) String motivo,
      @RequestParam(required = false) Long contaId,
      RedirectAttributes redirecionamento) {
    try {
      servico.ignorarManual(lancamentoId, motivo);
      redirecionamento.addFlashAttribute("mensagem", "Lançamento marcado como ignorado.");
    } catch (CampoInvalidoException e) {
      redirecionamento.addFlashAttribute("erro", e.getMessage());
    }
    return redirecionar(contaId);
  }

  private static String redirecionar(Long contaId) {
    return contaId == null ? "redirect:/conciliacao" : "redirect:/conciliacao?contaId=" + contaId;
  }
}
