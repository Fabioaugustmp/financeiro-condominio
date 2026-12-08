package br.com.condominio.financeiro.entrada;

import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.usuario.Acao;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import jakarta.validation.Valid;
import java.io.IOException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Telas de listagem e registro de transferências internas (FIN-047). */
@Controller
@RequestMapping("/transferencias")
class TransferenciaController {

  private final TransferenciaInternaService servico;
  private final VerificadorPerfil verificador;
  private final Clock clock;

  TransferenciaController(
      TransferenciaInternaService servico, VerificadorPerfil verificador, Clock clock) {
    this.servico = servico;
    this.verificador = verificador;
    this.clock = clock;
  }

  @GetMapping
  String lista(@RequestParam(required = false) String mes, Model modelo) {
    LocalDate competencia = interpretarMes(mes);
    modelo.addAttribute("transferencias", servico.listar(competencia));
    modelo.addAttribute("mes", mes == null ? "" : mes.trim());
    modelo.addAttribute("podeLancar", verificador.pode(Acao.LANCAR_ENTRADA));
    modelo.addAttribute("menuAtivo", "transferencias");
    return "transferencias/lista";
  }

  @GetMapping("/nova")
  String nova(Model modelo) {
    verificador.exigirAcao(Acao.LANCAR_ENTRADA);
    TransferenciaForm form = new TransferenciaForm();
    LocalDate hoje = LocalDate.now(clock);
    form.setData(hoje);
    form.setCompetencia(YearMonth.from(hoje).toString());
    modelo.addAttribute("form", form);
    return renderizarFormulario(modelo);
  }

  @PostMapping
  String salvar(
      @Valid @ModelAttribute("form") TransferenciaForm form,
      BindingResult erros,
      Model modelo,
      RedirectAttributes redirecionamento)
      throws IOException {
    verificador.exigirAcao(Acao.LANCAR_ENTRADA);
    if (erros.hasErrors()) {
      return renderizarFormulario(modelo);
    }
    TransferenciaDados dados;
    try {
      dados = form.paraDados();
    } catch (DateTimeParseException e) {
      erros.rejectValue("competencia", null, "Informe a competência no formato AAAA-MM.");
      return renderizarFormulario(modelo);
    }
    try {
      TransferenciaInterna salva = servico.registrar(dados);
      redirecionamento.addFlashAttribute(
          "mensagem", "Transferência " + salva.getCodigo() + " registrada.");
      return "redirect:/transferencias";
    } catch (CampoInvalidoException e) {
      erros.rejectValue(e.getCampo(), null, e.getMessage());
      return renderizarFormulario(modelo);
    }
  }

  private String renderizarFormulario(Model modelo) {
    modelo.addAttribute("contas", servico.listarContas());
    modelo.addAttribute("menuAtivo", "transferencias");
    return "transferencias/nova";
  }

  private static LocalDate interpretarMes(String mes) {
    if (mes == null || mes.isBlank()) {
      return null;
    }
    try {
      return YearMonth.parse(mes.trim()).atDay(1);
    } catch (DateTimeParseException e) {
      return null;
    }
  }
}
