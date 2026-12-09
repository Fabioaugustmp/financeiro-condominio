package br.com.condominio.financeiro.seguranca;

import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import java.util.Locale;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Carrega usuários cadastrados, ativos e com senha configurada para o login por e-mail e senha
 * (FIN-074).
 */
@Service
public class UsuarioDetailsService implements UserDetailsService {

  private final UsuarioRepository usuarios;

  public UsuarioDetailsService(UsuarioRepository usuarios) {
    this.usuarios = usuarios;
  }

  @Override
  @Transactional(readOnly = true)
  public UserDetails loadUserByUsername(String email) {
    if (email == null || email.isBlank()) {
      throw new UsernameNotFoundException("E-mail não informado.");
    }
    String normalizado = email.trim().toLowerCase(Locale.ROOT);
    Usuario usuario =
        usuarios
            .findByEmail(normalizado)
            .filter(Usuario::isAtivo)
            .filter(Usuario::temSenha)
            .orElseThrow(() -> new UsernameNotFoundException("Credenciais inválidas."));
    return new UsuarioAutenticado(usuario);
  }
}
