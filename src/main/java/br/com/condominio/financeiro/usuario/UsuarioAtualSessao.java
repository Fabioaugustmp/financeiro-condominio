package br.com.condominio.financeiro.usuario;

import jakarta.servlet.http.HttpSession;
import java.util.List;
import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Seletor provisório de usuário na sessão HTTP, restrito exclusivamente ao perfil {@code local}
 * (FIN-009, FIN-075). Nunca é carregado em {@code prod}.
 */
@Component
@Profile("local")
public class UsuarioAtualSessao {

  static final String CHAVE_SESSAO = "usuarioEmUsoId";

  private final UsuarioRepository usuarios;

  UsuarioAtualSessao(UsuarioRepository usuarios) {
    this.usuarios = usuarios;
  }

  public Optional<Usuario> atual() {
    return idNaSessao().flatMap(usuarios::findById).filter(Usuario::isAtivo);
  }

  /** Guarda o usuário escolhido na sessão e sincroniza o SecurityContext no perfil local. */
  void registrar(Usuario usuario) {
    HttpSession sessao = sessao(true);
    if (sessao == null) {
      throw new IllegalStateException("Escolher usuário exige uma requisição web.");
    }
    sessao.setAttribute(CHAVE_SESSAO, usuario.getId());

    UsernamePasswordAuthenticationToken auth =
        UsernamePasswordAuthenticationToken.authenticated(
            usuario.getEmail(),
            null,
            List.of(new SimpleGrantedAuthority("ROLE_" + usuario.getPerfil().name())));
    SecurityContext contexto = SecurityContextHolder.createEmptyContext();
    contexto.setAuthentication(auth);
    SecurityContextHolder.setContext(contexto);
    sessao.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, contexto);
  }

  private Optional<Long> idNaSessao() {
    HttpSession sessao = sessao(false);
    if (sessao == null) {
      return Optional.empty();
    }
    return Optional.ofNullable((Long) sessao.getAttribute(CHAVE_SESSAO));
  }

  private static HttpSession sessao(boolean criar) {
    if (!(RequestContextHolder.getRequestAttributes()
        instanceof ServletRequestAttributes atributos)) {
      return null;
    }
    return atributos.getRequest().getSession(criar);
  }
}
