package br.com.condominio.financeiro.seguranca;

import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtual;
import br.com.condominio.financeiro.usuario.UsuarioAtualSessao;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import java.util.Locale;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Component;

/**
 * Implementação de {@link UsuarioAtual} baseada no {@code SecurityContext} do Spring Security
 * (FIN-075). No perfil {@code local}, aceita fallback do seletor provisório quando não há
 * autenticação explícita.
 */
@Component
public class UsuarioAtualSeguranca implements UsuarioAtual {

  private final UsuarioRepository usuarios;
  private final ObjectProvider<UsuarioAtualSessao> seletorLocal;

  public UsuarioAtualSeguranca(
      UsuarioRepository usuarios, ObjectProvider<UsuarioAtualSessao> seletorLocal) {
    this.usuarios = usuarios;
    this.seletorLocal = seletorLocal;
  }

  @Override
  public Optional<Usuario> atual() {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    if (auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken)) {
      String email = extrairEmail(auth);
      if (email != null && !email.isBlank()) {
        // Sem flush: este método é chamado pela auditoria no meio do flush (ver o repositório).
        return usuarios
            .buscarPorEmailSemFlush(email.trim().toLowerCase(Locale.ROOT))
            .filter(Usuario::isAtivo);
      }
    }
    UsuarioAtualSessao sessao = seletorLocal.getIfAvailable();
    return sessao == null ? Optional.empty() : sessao.atual();
  }

  private static String extrairEmail(Authentication auth) {
    Object principal = auth.getPrincipal();
    if (principal instanceof UsuarioAutenticado ua) {
      return ua.getEmail();
    }
    if (principal instanceof OAuth2User oauth) {
      Object email = oauth.getAttributes().get("email");
      if (email != null) {
        return email.toString();
      }
    }
    if (principal instanceof UserDetails ud) {
      return ud.getUsername();
    }
    if (principal instanceof String s) {
      return s;
    }
    return auth.getName();
  }
}
