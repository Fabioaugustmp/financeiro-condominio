package br.com.condominio.financeiro.despesa;

import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.despesa.regras.ValidacaoDespesaException;
import br.com.condominio.financeiro.despesa.regras.ViolacaoRegra;
import jakarta.validation.Valid;
import java.io.IOException;
import java.time.Clock;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.Set;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Tela Nova despesa e fragmentos HTMX de busca e preenchimento automático (FIN-030). */
@Controller
@RequestMapping("/despesas")
class DespesaController {

  private static final Set<String> CAMPOS_FORMULARIO =
      Set.of(
          "fornecedorId",
          "categoriaId",
          "contratoId",
          "descricao",
          "competencia",
          "nfNumero",
          "nfData",
          "parcela",
          "totalParcelas",
          "vencimento",
          "dataPagamento",
          "formaPagamento",
          "contaId",
          "origemRecurso",
          "valorLiquido",
          "issRetido",
          "federalRetido",
          "tipoGasto",
          "justificativaValor");

  private final DespesaService servico;
  private final Clock clock;

  DespesaController(DespesaService servico, Clock clock) {
    this.servico = servico;
    this.clock = clock;
  }

  @GetMapping("/nova")
  String nova(Model modelo) {
    DespesaForm form = new DespesaForm();
    form.setCompetencia(YearMonth.now(clock).toString());
    modelo.addAttribute("form", form);
    return renderizarFormulario(modelo, form);
  }

  @GetMapping("/nova/fornecedores")
  String buscarFornecedores(
      @RequestParam(name = "buscaFornecedor", required = false) String busca,
      @RequestParam(required = false) Long selecionadoId,
      Model modelo) {
    modelo.addAttribute("fornecedores", servico.buscarFornecedoresParaLancamento(busca));
    modelo.addAttribute("selecionadoId", selecionadoId);
    return "despesas/nova :: opcoesFornecedor";
  }

  @GetMapping("/nova/dados-fornecedor")
  String dadosFornecedor(@RequestParam(required = false) Long fornecedorId, Model modelo) {
    FormularioDespesaAux.SugestaoFornecedor sugestao = servico.sugestaoFornecedor(fornecedorId);
    FormularioDespesaAux.Opcoes opcoes = servico.opcoesFormulario(fornecedorId);
    modelo.addAttribute("categorias", opcoes.categorias());
    modelo.addAttribute("contratos", sugestao.contratos());
    modelo.addAttribute("categoriaSelecionadaId", sugestao.categoriaPadraoId());
    modelo.addAttribute("contratoSelecionadoId", null);
    return "despesas/nova :: blocoCategoriaContrato";
  }

  @GetMapping("/nova/dados-contrato")
  String dadosContrato(@RequestParam(required = false) Long contratoId, Model modelo) {
    FormularioDespesaAux.SugestaoContrato sugestao = servico.sugestaoContrato(contratoId);
    modelo.addAttribute("sugestaoContrato", sugestao);
    return "despesas/nova :: blocoParcelasValor";
  }

  @PostMapping
  String salvar(
      @Valid @ModelAttribute("form") DespesaForm form,
      BindingResult erros,
      @RequestParam(defaultValue = "enviar") String acao,
      Model modelo,
      RedirectAttributes redirecionamento)
      throws IOException {
    if (erros.hasErrors()) {
      return renderizarFormulario(modelo, form);
    }
    DespesaDados dados;
    try {
      dados = form.paraDados();
    } catch (DateTimeParseException | NumberFormatException e) {
      erros.rejectValue("competencia", null, "Informe a competência no formato MM/AAAA.");
      return renderizarFormulario(modelo, form);
    }

    try {
      Despesa salva =
          "rascunho".equalsIgnoreCase(acao) ? servico.salvarRascunho(dados) : servico.lancar(dados);
      String msg =
          salva.getStatus() == StatusDespesa.RASCUNHO
              ? "Rascunho " + salva.getCodigo() + " salvo."
              : "Despesa " + salva.getCodigo() + " enviada para aprovação.";
      redirecionamento.addFlashAttribute("mensagem", msg);
      return "redirect:/despesas/nova";
    } catch (ValidacaoDespesaException e) {
      for (ViolacaoRegra v : e.getViolacoes()) {
        registrarErro(erros, v.campo(), v.mensagem());
      }
      return renderizarFormulario(modelo, form);
    } catch (CampoInvalidoException e) {
      registrarErro(erros, e.getCampo(), e.getMessage());
      return renderizarFormulario(modelo, form);
    }
  }

  private static void registrarErro(BindingResult erros, String campo, String mensagem) {
    if ("comprovantes".equals(campo)) {
      erros.rejectValue("arquivo", null, mensagem);
    } else if (CAMPOS_FORMULARIO.contains(campo)) {
      erros.rejectValue(campo, null, mensagem);
    } else {
      erros.reject("validacao", mensagem);
    }
  }

  private String renderizarFormulario(Model modelo, DespesaForm form) {
    FormularioDespesaAux.Opcoes opcoes = servico.opcoesFormulario(form.getFornecedorId());
    modelo.addAttribute("fornecedores", opcoes.fornecedores());
    modelo.addAttribute("categorias", opcoes.categorias());
    modelo.addAttribute("contratos", opcoes.contratos());
    modelo.addAttribute("contas", opcoes.contas());
    modelo.addAttribute("formasPagamento", FormaPagamento.values());
    modelo.addAttribute("origensRecurso", OrigemRecurso.values());
    modelo.addAttribute("tiposGasto", TipoGasto.values());
    modelo.addAttribute("tiposComprovante", TipoComprovante.values());
    modelo.addAttribute("menuAtivo", "nova-despesa");
    return "despesas/nova";
  }
}
