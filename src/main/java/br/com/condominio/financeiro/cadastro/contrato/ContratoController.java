package br.com.condominio.financeiro.cadastro.contrato;

import br.com.condominio.financeiro.cadastro.categoria.CategoriaRepository;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorRepository;
import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.comum.lista.ConsultaLista;
import br.com.condominio.financeiro.comum.lista.Htmx;
import br.com.condominio.financeiro.comum.lista.PaginaLista;
import br.com.condominio.financeiro.comum.lista.ParametrosLista;
import br.com.condominio.financeiro.usuario.Acao;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.io.IOException;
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

/** Telas do cadastro de contratos. Quem não é FINANCEIRO só vê a lista. */
@Controller
@RequestMapping("/cadastros/contratos")
class ContratoController {

  private final ContratoService servico;
  private final FornecedorRepository fornecedores;
  private final CategoriaRepository categorias;
  private final VerificadorPerfil verificador;

  ContratoController(
      ContratoService servico,
      FornecedorRepository fornecedores,
      CategoriaRepository categorias,
      VerificadorPerfil verificador) {
    this.servico = servico;
    this.fornecedores = fornecedores;
    this.categorias = categorias;
    this.verificador = verificador;
  }

  /** Lista com busca, filtro de situação, ordenação e paginação no banco (FIN-101). */
  @GetMapping
  String lista(
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String situacao,
      @RequestParam(required = false) String ordem,
      @RequestParam(required = false) String pagina,
      @RequestParam(required = false) String tamanho,
      HttpServletRequest requisicao,
      Model modelo) {
    FiltroContratos filtro =
        new FiltroContratos(ParametrosLista.enumeracao(SituacaoContrato.class, situacao), q);
    ConsultaLista consulta = ConsultaLista.de(q, pagina, tamanho, ordem, FiltroContratos.ORDENACAO);
    PaginaLista<Contrato> lista =
        PaginaLista.de(
                servico.pesquisar(filtro, consulta),
                consulta,
                "/cadastros/contratos",
                "resultados-contratos")
            .filtro(
                "situacao",
                filtro.situacao(),
                "Situação",
                filtro.situacao() == null ? null : filtro.situacao().getRotulo());
    modelo.addAttribute("filtro", filtro);
    modelo.addAttribute("lista", lista);
    modelo.addAttribute("podeEditar", verificador.pode(Acao.EDITAR_CADASTROS));
    if (Htmx.parcial(requisicao)) {
      return "cadastros/contratos/lista :: resultados";
    }
    modelo.addAttribute("situacoes", SituacaoContrato.values());
    modelo.addAttribute("menuAtivo", "contratos");
    return "cadastros/contratos/lista";
  }

  @GetMapping("/{id}")
  String ficha(@PathVariable Long id, Model modelo) {
    modelo.addAttribute("ficha", servico.ficha(id));
    modelo.addAttribute("podeEditar", verificador.pode(Acao.EDITAR_CADASTROS));
    modelo.addAttribute("menuAtivo", "contratos");
    return "cadastros/contratos/ficha";
  }

  @GetMapping("/novo")
  String novo(Model modelo) {
    modelo.addAttribute("form", new ContratoForm());
    return formulario(modelo, null);
  }

  @PostMapping
  String criar(
      @Valid @ModelAttribute("form") ContratoForm form,
      BindingResult erros,
      Model modelo,
      RedirectAttributes redirecionamento)
      throws IOException {
    if (erros.hasErrors()) {
      return formulario(modelo, null);
    }
    try {
      servico.criar(form.paraDados());
    } catch (CampoInvalidoException e) {
      erros.rejectValue(campoNoFormulario(e.getCampo()), null, e.getMessage());
      return formulario(modelo, null);
    }
    redirecionamento.addFlashAttribute("mensagem", "Contrato cadastrado.");
    return "redirect:/cadastros/contratos";
  }

  @GetMapping("/{id}/editar")
  String editar(@PathVariable Long id, Model modelo) {
    modelo.addAttribute("form", ContratoForm.de(servico.buscar(id)));
    return formulario(modelo, id);
  }

  @PostMapping("/{id}")
  String alterar(
      @PathVariable Long id,
      @Valid @ModelAttribute("form") ContratoForm form,
      BindingResult erros,
      Model modelo,
      RedirectAttributes redirecionamento)
      throws IOException {
    if (erros.hasErrors()) {
      return formulario(modelo, id);
    }
    try {
      servico.alterar(id, form.paraDados());
    } catch (CampoInvalidoException e) {
      erros.rejectValue(campoNoFormulario(e.getCampo()), null, e.getMessage());
      return formulario(modelo, id);
    }
    redirecionamento.addFlashAttribute("mensagem", "Contrato salvo.");
    return "redirect:/cadastros/contratos";
  }

  /** O serviço chama o arquivo de "arquivo"; no formulário a propriedade é "pdf". */
  private static String campoNoFormulario(String campo) {
    return "arquivo".equals(campo) ? "pdf" : campo;
  }

  private String formulario(Model modelo, Long id) {
    modelo.addAttribute("id", id);
    modelo.addAttribute("fornecedores", fornecedores.findAllByOrderByNomeAsc());
    modelo.addAttribute("categorias", categorias.findAllByOrderByNomeAsc());
    modelo.addAttribute("situacoes", SituacaoContrato.values());
    modelo.addAttribute("menuAtivo", "contratos");
    return "cadastros/contratos/formulario";
  }
}
