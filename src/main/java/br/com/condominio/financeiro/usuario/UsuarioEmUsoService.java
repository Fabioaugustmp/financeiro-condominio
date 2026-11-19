package br.com.condominio.financeiro.usuario;

import java.util.List;
import org.springframework.stereotype.Service;

/** Regras do seletor provisório: só usuários ativos podem ser escolhidos. */
@Service
public class UsuarioEmUsoService {

  private final UsuarioRepository usuarios;
  private final UsuarioAtualSessao sessao;

  UsuarioEmUsoService(UsuarioRepository usuarios, UsuarioAtualSessao sessao) {
    this.usuarios = usuarios;
    this.sessao = sessao;
  }

  public List<Usuario> listarAtivos() {
    return usuarios.findByAtivoTrueOrderByNomeAsc();
  }

  public void escolher(Long usuarioId) {
    Usuario escolhido =
        usuarios
            .findById(usuarioId)
            .filter(Usuario::isAtivo)
            .orElseThrow(UsuarioIndisponivelException::new);
    sessao.registrar(escolhido.getId());
  }
}
