package br.com.condominio.financeiro.seguranca;

import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.usuario.CadastroUsuarioService;
import br.com.condominio.financeiro.usuario.UsuarioAtual;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Telas de login, acesso não liberado, acesso negado e alteração da própria senha (FIN-074). */
@Controller
class LoginController {

  private final ObjectProvider<ClientRegistrationRepository> oauthClients;
  private final CadastroUsuarioService cadastroUsuarioService;
  private final UsuarioAtual usuarioAtual;

  LoginController(
      ObjectProvider<ClientRegistrationRepository> oauthClients,
      CadastroUsuarioService cadastroUsuarioService,
      UsuarioAtual usuarioAtual) {
    this.oauthClients = oauthClients;
    this.cadastroUsuarioService = cadastroUsuarioService;
    this.usuarioAtual = usuarioAtual;
  }

  @GetMapping("/login")
  String login(
      @RequestParam(required = false) String erro,
      @RequestParam(required = false) String saiu,
      Model modelo) {
    modelo.addAttribute("erro", erro != null);
    modelo.addAttribute("saiu", saiu != null);
    modelo.addAttribute("googleHabilitado", oauthClients.getIfAvailable() != null);
    return "seguranca/login";
  }

  @GetMapping("/acesso-nao-liberado")
  String acessoNaoLiberado(HttpServletResponse resposta) {
    resposta.setStatus(HttpServletResponse.SC_FORBIDDEN);
    return "seguranca/acesso-nao-liberado";
  }

  @RequestMapping("/acesso-negado")
  String acessoNegado(HttpServletResponse resposta) {
    resposta.setStatus(HttpServletResponse.SC_FORBIDDEN);
    return "erro/acesso-negado";
  }

  @GetMapping("/minha-senha")
  String minhaSenha(Model modelo) {
    modelo.addAttribute("temSenhaAtual", usuarioAtual.obter().temSenha());
    modelo.addAttribute("menuAtivo", "minha-senha");
    return "seguranca/minha-senha";
  }

  @PostMapping("/minha-senha")
  String alterarMinhaSenha(
      @RequestParam(required = false) String senhaAtual,
      @RequestParam String novaSenha,
      @RequestParam String confirmacao,
      Model modelo,
      RedirectAttributes redirecionamento) {
    try {
      cadastroUsuarioService.alterarPropriaSenha(senhaAtual, novaSenha, confirmacao);
    } catch (CampoInvalidoException e) {
      modelo.addAttribute("temSenhaAtual", usuarioAtual.obter().temSenha());
      modelo.addAttribute("erroCampo", e.getCampo());
      modelo.addAttribute("erro", e.getMessage());
      modelo.addAttribute("menuAtivo", "minha-senha");
      return "seguranca/minha-senha";
    }
    redirecionamento.addFlashAttribute("mensagem", "Senha alterada com sucesso.");
    return "redirect:/minha-senha";
  }
}
