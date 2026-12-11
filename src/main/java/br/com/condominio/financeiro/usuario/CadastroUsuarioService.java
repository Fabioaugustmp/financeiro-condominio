package br.com.condominio.financeiro.usuario;

import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.comum.RegistroNaoEncontradoException;
import br.com.condominio.financeiro.comum.lista.BuscaTexto;
import br.com.condominio.financeiro.comum.lista.ConsultaLista;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.data.domain.Page;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cadastro de usuários (FINANCEIRO e ADMIN). Protege contra remoção/desativação do último
 * FINANCEIRO ativo e do último ADMIN ativo, e gerencia senhas com hash BCrypt (FIN-019, FIN-074).
 */
@Service
public class CadastroUsuarioService {

  public static final int TAMANHO_MINIMO_SENHA = 8;

  private final UsuarioRepository usuarios;
  private final UsuarioAtual usuarioAtual;
  private final VerificadorPerfil verificador;
  private final PasswordEncoder passwordEncoder;

  public CadastroUsuarioService(
      UsuarioRepository usuarios,
      UsuarioAtual usuarioAtual,
      VerificadorPerfil verificador,
      PasswordEncoder passwordEncoder) {
    this.usuarios = usuarios;
    this.usuarioAtual = usuarioAtual;
    this.verificador = verificador;
    this.passwordEncoder = passwordEncoder;
  }

  @Transactional(readOnly = true)
  public Page<Usuario> pesquisar(FiltroUsuarios filtro, ConsultaLista consulta) {
    verificador.exigirAcao(Acao.EDITAR_CADASTROS);
    Specification<Usuario> spec =
        (root, query, cb) -> {
          List<Predicate> predicados = new ArrayList<>();
          if (filtro.perfil() != null) {
            predicados.add(cb.equal(root.get("perfil"), filtro.perfil()));
          }
          String situacao = filtro.situacaoValida();
          if (situacao != null) {
            predicados.add(cb.equal(root.get("ativo"), FiltroUsuarios.ATIVOS.equals(situacao)));
          }
          Predicate busca =
              BuscaTexto.contem(
                  cb, filtro.busca(), root.<String>get("nome"), root.<String>get("email"));
          if (busca != null) {
            predicados.add(busca);
          }
          return cb.and(predicados.toArray(new Predicate[0]));
        };
    return consulta.executar(p -> usuarios.findAll(spec, p));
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
    if (dados.perfil() == null) {
      throw new CampoInvalidoException("perfil", "Escolha um perfil.");
    }
    String email = normalizarEmail(dados.email());
    validarEmailUnico(email, null);
    Usuario novo = Usuario.novo(email, dados.nome().trim(), dados.perfil());
    if (!dados.ativo()) {
      novo.desativar();
    }
    aplicarSenhaOpcional(novo, dados.senha());
    return usuarios.save(novo);
  }

  @Transactional
  public Usuario alterar(Long id, DadosUsuario dados) {
    verificador.exigirAcao(Acao.EDITAR_CADASTROS);
    if (dados.perfil() == null) {
      throw new CampoInvalidoException("perfil", "Escolha um perfil.");
    }
    Usuario usuario = buscar(id);
    String email = normalizarEmail(dados.email());
    validarEmailUnico(email, id);
    boolean ativo = dados.ativo();

    protegerUltimoAtivo(
        usuario,
        dados.perfil(),
        ativo,
        Perfil.FINANCEIRO,
        "Não é possível desativar ou trocar o perfil do último usuário financeiro ativo.");
    protegerUltimoAtivo(
        usuario,
        dados.perfil(),
        ativo,
        Perfil.ADMIN,
        "Não é possível desativar ou trocar o perfil do último administrador ativo.");

    usuario.alterar(email, dados.nome().trim(), dados.perfil(), ativo);
    aplicarSenhaOpcional(usuario, dados.senha());
    return usuario;
  }

  /** Permite ao usuário autenticado alterar a própria senha (exige a senha atual se já houver). */
  @Transactional
  public void alterarPropriaSenha(String senhaAtual, String novaSenha, String confirmacao) {
    verificador.exigirAcao(Acao.VISUALIZAR);
    Usuario atual = usuarioAtual.obter();
    Usuario gerenciado =
        usuarios
            .findById(atual.getId())
            .orElseThrow(() -> new RegistroNaoEncontradoException("Usuário não encontrado."));
    if (gerenciado.temSenha()
        && (senhaAtual == null
            || !passwordEncoder.matches(senhaAtual, gerenciado.getSenhaHash()))) {
      throw new CampoInvalidoException("senhaAtual", "A senha atual está incorreta.");
    }
    validarNovaSenha(novaSenha);
    if (confirmacao == null || !novaSenha.equals(confirmacao)) {
      throw new CampoInvalidoException(
          "confirmacao", "A confirmação não confere com a nova senha.");
    }
    gerenciado.definirSenhaHash(passwordEncoder.encode(novaSenha));
  }

  private void protegerUltimoAtivo(
      Usuario usuario, Perfil novoPerfil, boolean novoAtivo, Perfil protegido, String mensagem) {
    boolean eraAtivo = usuario.isAtivo() && usuario.getPerfil() == protegido;
    boolean continuaAtivo = novoAtivo && novoPerfil == protegido;
    if (eraAtivo && !continuaAtivo && usuarios.countByPerfilAndAtivoTrue(protegido) <= 1) {
      throw new CampoInvalidoException("ativo", mensagem);
    }
  }

  private void aplicarSenhaOpcional(Usuario usuario, String senha) {
    if (senha == null || senha.isBlank()) {
      return;
    }
    validarNovaSenha(senha);
    usuario.definirSenhaHash(passwordEncoder.encode(senha));
  }

  private static void validarNovaSenha(String senha) {
    if (senha == null || senha.length() < TAMANHO_MINIMO_SENHA) {
      throw new CampoInvalidoException(
          "senha", "A senha precisa ter pelo menos " + TAMANHO_MINIMO_SENHA + " caracteres.");
    }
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
