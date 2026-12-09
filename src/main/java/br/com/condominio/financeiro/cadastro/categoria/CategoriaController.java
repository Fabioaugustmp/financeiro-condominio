package br.com.condominio.financeiro.cadastro.categoria;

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

/** Telas do cadastro de categorias. Quem não pode editar só vê a lista. */
@Controller
@RequestMapping("/cadastros/categorias")
class CategoriaController {

  private final CategoriaService servico;
  private final VerificadorPerfil verificador;

  CategoriaController(CategoriaService servico, VerificadorPerfil verificador) {
    this.servico = servico;
    this.verificador = verificador;
  }

  @GetMapping
  String lista(@RequestParam(required = false) String busca, Model modelo) {
    modelo.addAttribute("categorias", servico.listar(busca));
    modelo.addAttribute("busca", busca);
    modelo.addAttribute("podeEditar", verificador.pode(Acao.EDITAR_CADASTROS));
    modelo.addAttribute("menuAtivo", "categorias");
    return "cadastros/categorias/lista";
  }

  @GetMapping("/nova")
  String nova(Model modelo) {
    modelo.addAttribute("form", new CategoriaForm());
    return formulario(modelo, null);
  }

  @PostMapping
  String criar(
      @Valid @ModelAttribute("form") CategoriaForm form,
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
    redirecionamento.addFlashAttribute("mensagem", "Categoria cadastrada.");
    return "redirect:/cadastros/categorias";
  }

  @GetMapping("/{id}/editar")
  String editar(@PathVariable Long id, Model modelo) {
    Categoria categoria = servico.buscar(id);
    modelo.addAttribute("form", CategoriaForm.de(categoria));
    return formulario(modelo, id);
  }

  @PostMapping("/{id}")
  String alterar(
      @PathVariable Long id,
      @Valid @ModelAttribute("form") CategoriaForm form,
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
    redirecionamento.addFlashAttribute("mensagem", "Categoria salva.");
    return "redirect:/cadastros/categorias";
  }

  private String formulario(Model modelo, Long id) {
    modelo.addAttribute("id", id);
    modelo.addAttribute("grupos", GrupoCategoria.values());
    modelo.addAttribute("menuAtivo", "categorias");
    return "cadastros/categorias/formulario";
  }
}
