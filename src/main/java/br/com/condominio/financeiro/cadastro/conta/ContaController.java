package br.com.condominio.financeiro.cadastro.conta;

import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.comum.lista.ConsultaLista;
import br.com.condominio.financeiro.comum.lista.Htmx;
import br.com.condominio.financeiro.comum.lista.PaginaLista;
import br.com.condominio.financeiro.comum.lista.ParametrosLista;
import br.com.condominio.financeiro.usuario.Acao;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Telas do cadastro de contas. Quem não é FINANCEIRO só vê a lista. */
@Controller
@RequestMapping("/cadastros/contas")
class ContaController {

  private final ContaService servico;
  private final VerificadorPerfil verificador;

  ContaController(ContaService servico, VerificadorPerfil verificador) {
    this.servico = servico;
    this.verificador = verificador;
  }

  /** Lista com busca, filtro de tipo, ordenação e paginação no banco (FIN-101). */
  @GetMapping
  String lista(
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String tipo,
      @RequestParam(required = false) String ordem,
      @RequestParam(required = false) String pagina,
      @RequestParam(required = false) String tamanho,
      HttpServletRequest requisicao,
      Model modelo) {
    FiltroContas filtro = new FiltroContas(ParametrosLista.enumeracao(TipoConta.class, tipo), q);
    ConsultaLista consulta = ConsultaLista.de(q, pagina, tamanho, ordem, FiltroContas.ORDENACAO);
    PaginaLista<Conta> lista =
        PaginaLista.de(
                servico.pesquisar(filtro, consulta),
                consulta,
                "/cadastros/contas",
                "resultados-contas")
            .filtro(
                "tipo",
                filtro.tipo(),
                "Tipo",
                filtro.tipo() == null ? null : filtro.tipo().getRotulo());
    modelo.addAttribute("filtro", filtro);
    modelo.addAttribute("lista", lista);
    modelo.addAttribute("podeEditar", verificador.pode(Acao.EDITAR_CADASTROS));
    if (Htmx.parcial(requisicao)) {
      return "cadastros/contas/lista :: resultados";
    }
    modelo.addAttribute("tipos", TipoConta.values());
    modelo.addAttribute("menuAtivo", "contas");
    return "cadastros/contas/lista";
  }

  @GetMapping("/nova")
  String nova(Model modelo) {
    modelo.addAttribute("form", new ContaForm());
    return formulario(modelo, null);
  }

  @PostMapping
  String criar(
      @Valid @ModelAttribute("form") ContaForm form,
      BindingResult erros,
      Model modelo,
      RedirectAttributes redirecionamento) {
    if (erros.hasErrors()) {
      return formulario(modelo, null);
    }
    try {
      servico.criar(form.paraDados());
    } catch (CampoInvalidoException e) {
      erros.rejectValue(e.getCampo(), null, e.getMessage());
      return formulario(modelo, null);
    }
    redirecionamento.addFlashAttribute("mensagem", "Conta cadastrada.");
    return "redirect:/cadastros/contas";
  }

  @GetMapping("/{id}/editar")
  String editar(@PathVariable Long id, Model modelo) {
    modelo.addAttribute("form", ContaForm.de(servico.buscar(id)));
    return formulario(modelo, id);
  }

  @PostMapping("/{id}")
  String alterar(
      @PathVariable Long id,
      @Valid @ModelAttribute("form") ContaForm form,
      BindingResult erros,
      Model modelo,
      RedirectAttributes redirecionamento) {
    if (erros.hasErrors()) {
      return formulario(modelo, id);
    }
    try {
      servico.alterar(id, form.paraDados());
    } catch (CampoInvalidoException e) {
      erros.rejectValue(e.getCampo(), null, e.getMessage());
      return formulario(modelo, id);
    }
    redirecionamento.addFlashAttribute("mensagem", "Conta salva.");
    return "redirect:/cadastros/contas";
  }

  private String formulario(Model modelo, Long id) {
    modelo.addAttribute("id", id);
    modelo.addAttribute("tipos", TipoConta.values());
    modelo.addAttribute("menuAtivo", "contas");
    return "cadastros/contas/formulario";
  }
}
