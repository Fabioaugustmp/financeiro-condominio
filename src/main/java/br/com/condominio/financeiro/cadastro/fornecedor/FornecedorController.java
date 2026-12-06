package br.com.condominio.financeiro.cadastro.fornecedor;

import br.com.condominio.financeiro.cadastro.categoria.CategoriaRepository;
import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.usuario.Acao;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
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

/** Telas do cadastro de fornecedores. Quem não pode editar só vê a lista. */
@Controller
@RequestMapping("/cadastros/fornecedores")
class FornecedorController {

  private final FornecedorService servico;
  private final CategoriaRepository categorias;
  private final VerificadorPerfil verificador;

  FornecedorController(
      FornecedorService servico, CategoriaRepository categorias, VerificadorPerfil verificador) {
    this.servico = servico;
    this.categorias = categorias;
    this.verificador = verificador;
  }

  @GetMapping
  String lista(
      @RequestParam(required = false) String busca,
      @RequestParam(name = "semDocumento", defaultValue = "false") boolean semDocumento,
      Model modelo) {
    modelo.addAttribute("fornecedores", servico.listar(busca, semDocumento));
    modelo.addAttribute("busca", busca);
    modelo.addAttribute("semDocumento", semDocumento);
    modelo.addAttribute("podeEditar", verificador.pode(Acao.EDITAR_CADASTROS));
    modelo.addAttribute("podePropor", verificador.pode(Acao.PROPOR_FORNECEDOR));
    modelo.addAttribute("menuAtivo", "fornecedores");
    return "cadastros/fornecedores/lista";
  }

  @GetMapping("/novo")
  String novo(Model modelo) {
    modelo.addAttribute("form", new FornecedorForm());
    return formulario(modelo, null, null);
  }

  @PostMapping
  String criar(
      @Valid @ModelAttribute("form") FornecedorForm form,
      BindingResult erros,
      Model modelo,
      RedirectAttributes redirecionamento) {
    if (erros.hasErrors()) {
      return formulario(modelo, null, null);
    }
    try {
      servico.criar(form.paraDados());
    } catch (CampoInvalidoException e) {
      erros.rejectValue(e.getCampo(), null, e.getMessage());
      return formulario(modelo, null, null);
    }
    redirecionamento.addFlashAttribute("mensagem", "Fornecedor cadastrado.");
    return "redirect:/cadastros/fornecedores";
  }

  @GetMapping("/{id}/historico")
  String historico(@PathVariable Long id, Model modelo) {
    Fornecedor fornecedor = servico.buscar(id);
    modelo.addAttribute("fornecedor", fornecedor);
    modelo.addAttribute("historico", servico.historico(id));
    modelo.addAttribute("podeEditar", verificador.pode(Acao.EDITAR_CADASTROS));
    modelo.addAttribute("menuAtivo", "fornecedores");
    return "cadastros/fornecedores/historico";
  }

  @GetMapping("/{id}/editar")
  String editar(@PathVariable Long id, Model modelo) {
    Fornecedor fornecedor = servico.buscar(id);
    modelo.addAttribute("form", FornecedorForm.de(fornecedor));
    return formulario(modelo, id, fornecedor);
  }

  @PostMapping("/{id}")
  String alterar(
      @PathVariable Long id,
      @Valid @ModelAttribute("form") FornecedorForm form,
      BindingResult erros,
      Model modelo,
      RedirectAttributes redirecionamento) {
    if (erros.hasErrors()) {
      return formulario(modelo, id, servico.buscar(id));
    }
    try {
      servico.alterar(id, form.paraDados());
    } catch (CampoInvalidoException e) {
      erros.rejectValue(e.getCampo(), null, e.getMessage());
      return formulario(modelo, id, servico.buscar(id));
    }
    redirecionamento.addFlashAttribute("mensagem", "Fornecedor salvo.");
    return "redirect:/cadastros/fornecedores";
  }

  private String formulario(Model modelo, Long id, Fornecedor fornecedor) {
    modelo.addAttribute("id", id);
    modelo.addAttribute("fornecedor", fornecedor);
    modelo.addAttribute("historico", id == null ? java.util.List.of() : servico.historico(id));
    modelo.addAttribute("tipos", TipoFornecedor.values());
    modelo.addAttribute("situacoes", SituacaoFornecedor.values());
    modelo.addAttribute("categorias", categorias.findAllByOrderByNomeAsc());
    modelo.addAttribute("podeAtivar", verificador.pode(Acao.EDITAR_CADASTROS));
    modelo.addAttribute("menuAtivo", "fornecedores");
    return "cadastros/fornecedores/formulario";
  }
}
