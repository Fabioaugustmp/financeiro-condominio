package br.com.condominio.financeiro.usuario;

import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.comum.lista.ConsultaLista;
import br.com.condominio.financeiro.comum.lista.Htmx;
import br.com.condominio.financeiro.comum.lista.PaginaLista;
import br.com.condominio.financeiro.comum.lista.ParametrosLista;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Cadastro de usuários e gestão de acessos (FINANCEIRO e ADMIN). */
@Controller
@RequestMapping("/cadastros/usuarios")
@PreAuthorize("hasAnyRole('FINANCEIRO', 'ADMIN')")
class CadastroUsuarioController {

  private final CadastroUsuarioService servico;

  CadastroUsuarioController(CadastroUsuarioService servico) {
    this.servico = servico;
  }

  /** Lista com busca, filtros, ordenação e paginação no banco (FIN-101). */
  @GetMapping
  String lista(
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String perfil,
      @RequestParam(required = false) String situacao,
      @RequestParam(required = false) String ordem,
      @RequestParam(required = false) String pagina,
      @RequestParam(required = false) String tamanho,
      HttpServletRequest requisicao,
      Model modelo) {
    FiltroUsuarios filtro =
        new FiltroUsuarios(ParametrosLista.enumeracao(Perfil.class, perfil), situacao, q);
    ConsultaLista consulta = ConsultaLista.de(q, pagina, tamanho, ordem, FiltroUsuarios.ORDENACAO);
    String situacaoValida = filtro.situacaoValida();
    PaginaLista<Usuario> lista =
        PaginaLista.de(
                servico.pesquisar(filtro, consulta),
                consulta,
                "/cadastros/usuarios",
                "resultados-usuarios")
            .filtro(
                "perfil",
                filtro.perfil(),
                "Perfil",
                filtro.perfil() == null ? null : filtro.perfil().getRotulo())
            .filtro(
                "situacao",
                situacaoValida,
                "Situação",
                FiltroUsuarios.ATIVOS.equals(situacaoValida) ? "Ativos" : "Inativos");
    modelo.addAttribute("filtro", filtro);
    modelo.addAttribute("lista", lista);
    if (Htmx.parcial(requisicao)) {
      return "cadastros/usuarios/lista :: resultados";
    }
    modelo.addAttribute("perfis", Perfil.values());
    modelo.addAttribute("menuAtivo", "usuarios");
    return "cadastros/usuarios/lista";
  }

  @GetMapping("/novo")
  String novo(Model modelo) {
    modelo.addAttribute("ativo", true);
    return formulario(modelo, null, null, null, null, true);
  }

  @PostMapping
  String criar(
      @RequestParam String email,
      @RequestParam String nome,
      @RequestParam(required = false) Perfil perfil,
      @RequestParam(defaultValue = "false") boolean ativo,
      @RequestParam(required = false) String senha,
      Model modelo,
      RedirectAttributes redirecionamento) {
    try {
      servico.criar(new DadosUsuario(email, nome, perfil, ativo, senha));
    } catch (CampoInvalidoException e) {
      return formulario(modelo, null, email, nome, perfil, ativo, e);
    }
    redirecionamento.addFlashAttribute("mensagem", "Usuário cadastrado.");
    return "redirect:/cadastros/usuarios";
  }

  @GetMapping("/{id}/editar")
  String editar(@PathVariable Long id, Model modelo) {
    Usuario u = servico.buscar(id);
    return formulario(modelo, id, u.getEmail(), u.getNome(), u.getPerfil(), u.isAtivo());
  }

  @PostMapping("/{id}")
  String alterar(
      @PathVariable Long id,
      @RequestParam String email,
      @RequestParam String nome,
      @RequestParam(required = false) Perfil perfil,
      @RequestParam(defaultValue = "false") boolean ativo,
      @RequestParam(required = false) String senha,
      Model modelo,
      RedirectAttributes redirecionamento) {
    try {
      servico.alterar(id, new DadosUsuario(email, nome, perfil, ativo, senha));
    } catch (CampoInvalidoException e) {
      return formulario(modelo, id, email, nome, perfil, ativo, e);
    }
    redirecionamento.addFlashAttribute("mensagem", "Usuário salvo.");
    return "redirect:/cadastros/usuarios";
  }

  private String formulario(
      Model modelo, Long id, String email, String nome, Perfil perfil, boolean ativo) {
    return formulario(modelo, id, email, nome, perfil, ativo, null);
  }

  private String formulario(
      Model modelo,
      Long id,
      String email,
      String nome,
      Perfil perfil,
      boolean ativo,
      CampoInvalidoException erro) {
    modelo.addAttribute("id", id);
    modelo.addAttribute("email", email);
    modelo.addAttribute("nome", nome);
    modelo.addAttribute("perfil", perfil);
    modelo.addAttribute("ativo", ativo);
    modelo.addAttribute("perfis", Perfil.values());
    modelo.addAttribute("erroCampo", erro == null ? null : erro.getCampo());
    modelo.addAttribute("erro", erro == null ? null : erro.getMessage());
    modelo.addAttribute("menuAtivo", "usuarios");
    return "cadastros/usuarios/formulario";
  }
}
