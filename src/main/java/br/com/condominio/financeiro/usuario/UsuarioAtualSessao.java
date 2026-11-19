package br.com.condominio.financeiro.usuario;

import jakarta.servlet.http.HttpSession;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Implementação provisória de {@link UsuarioAtual} (FIN-009): o usuário escolhido no seletor fica
 * na sessão HTTP, sem senha. Fora de uma requisição web (jobs, testes sem MockMvc) não há usuário.
 */
@Component
class UsuarioAtualSessao implements UsuarioAtual {

  static final String CHAVE_SESSAO = "usuarioEmUsoId";

  private final UsuarioRepository usuarios;

  UsuarioAtualSessao(UsuarioRepository usuarios) {
    this.usuarios = usuarios;
  }

  @Override
  public Optional<Usuario> atual() {
    return idNaSessao().flatMap(usuarios::findById).filter(Usuario::isAtivo);
  }

  /** Guarda o usuário escolhido na sessão. A validação (existe e está ativo) é do serviço. */
  void registrar(Long usuarioId) {
    HttpSession sessao = sessao(true);
    if (sessao == null) {
      throw new IllegalStateException("Escolher usuário exige uma requisição web.");
    }
    sessao.setAttribute(CHAVE_SESSAO, usuarioId);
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
