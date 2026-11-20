package br.com.condominio.financeiro.cadastro.conta;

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

  @GetMapping
  String lista(Model modelo) {
    modelo.addAttribute("contas", servico.listar());
    modelo.addAttribute("podeEditar", verificador.pode(Acao.EDITAR_CADASTROS));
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
