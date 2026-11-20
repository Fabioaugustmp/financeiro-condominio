package br.com.condominio.financeiro.usuario;

import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.comum.RegistroNaoEncontradoException;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Cadastro de usuários. Só o FINANCEIRO. Não deixa o sistema sem um FINANCEIRO ativo. */
@Service
public class CadastroUsuarioService {

  private final UsuarioRepository usuarios;
  private final VerificadorPerfil verificador;

  public CadastroUsuarioService(UsuarioRepository usuarios, VerificadorPerfil verificador) {
    this.usuarios = usuarios;
    this.verificador = verificador;
  }

  @Transactional(readOnly = true)
  public List<Usuario> listar() {
    verificador.exigirAcao(Acao.EDITAR_CADASTROS);
    return usuarios.findAllByOrderByNomeAsc();
  }

  @Transactional(readOnly = true)
  public Usuario buscar(Long id) {
    verificador.exigirAcao(Acao.EDITAR_CADASTROS);
    return usuarios
        .findById(id)
        .orElseThrow(() -> new RegistroNaoEncontradoException("Usuário não encontrado."));
  }

  @Transactional
  public Usuario criar(DadosUsuario dados) {
    verificador.exigirAcao(Acao.EDITAR_CADASTROS);
    String email = normalizarEmail(dados.email());
    validarEmailUnico(email, null);
    return usuarios.save(Usuario.novo(email, dados.nome().trim(), dados.perfil()));
  }

  @Transactional
  public Usuario alterar(Long id, DadosUsuario dados) {
    verificador.exigirAcao(Acao.EDITAR_CADASTROS);
    Usuario usuario = buscar(id);
    String email = normalizarEmail(dados.email());
    validarEmailUnico(email, id);
    boolean ativo = dados.ativo();
    boolean eraFinanceiroAtivo = usuario.isAtivo() && usuario.getPerfil() == Perfil.FINANCEIRO;
    boolean continuaFinanceiroAtivo = ativo && dados.perfil() == Perfil.FINANCEIRO;
    if (eraFinanceiroAtivo
        && !continuaFinanceiroAtivo
        && usuarios.countByPerfilAndAtivoTrue(Perfil.FINANCEIRO) <= 1) {
      throw new CampoInvalidoException(
          "ativo",
          "Não é possível desativar ou trocar o perfil do último usuário financeiro ativo.");
    }
    usuario.alterar(email, dados.nome().trim(), dados.perfil(), ativo);
    return usuario;
  }

  private void validarEmailUnico(String email, Long idAtual) {
    boolean existe =
        idAtual == null
            ? usuarios.existsByEmail(email)
            : usuarios.existsByEmailAndIdNot(email, idAtual);
    if (existe) {
      throw new CampoInvalidoException("email", "Já existe um usuário com este e-mail.");
    }
  }

  private static String normalizarEmail(String email) {
    return email.trim().toLowerCase(Locale.ROOT);
  }
}
