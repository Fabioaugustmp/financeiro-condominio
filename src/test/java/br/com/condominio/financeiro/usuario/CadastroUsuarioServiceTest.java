package br.com.condominio.financeiro.usuario;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.comum.AcessoNegadoException;
import br.com.condominio.financeiro.comum.CampoInvalidoException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

@Import(UsuarioAtualFixoConfig.class)
@Transactional
class CadastroUsuarioServiceTest extends IntegracaoTest {

  @Autowired CadastroUsuarioService servico;
  @Autowired UsuarioRepository usuarios;
  @Autowired UsuarioAtualFixo usuarioAtual;

  @BeforeEach
  void financeiro() {
    usuarioAtual.definir(Usuario.novo("fin-usr@condominio.com", "Financeiro", Perfil.FINANCEIRO));
  }

  /** Desativa os FINANCEIROS que já estavam no banco (de outros testes), dentro desta transação. */
  private void semOutrosFinanceiros() {
    for (Usuario u : usuarios.findAll()) {
      if (u.getPerfil() == Perfil.FINANCEIRO && u.isAtivo()) {
        u.desativar();
      }
    }
    usuarios.flush();
  }

  @Test
  void criaUsuarioComEmailEmMinusculas() {
    Usuario criado =
        servico.criar(
            new DadosUsuario("  Maria.Usr@Condominio.COM ", "Maria", Perfil.REVISOR, true));

    assertThat(criado.getEmail()).isEqualTo("maria.usr@condominio.com");
    assertThat(servico.listar()).extracting(Usuario::getEmail).contains("maria.usr@condominio.com");
  }

  @Test
  void emailDuplicadoIgnorandoMaiusculasEhRecusadoNoCampoEmail() {
    servico.criar(new DadosUsuario("dup.usr@condominio.com", "Um", Perfil.SINDICO, true));

    assertThatThrownBy(() ->
            servico.criar(new DadosUsuario("DUP.USR@condominio.com", "Dois", Perfil.SINDICO, true)))
        .isInstanceOfSatisfying(
            CampoInvalidoException.class, e -> assertThat(e.getCampo()).isEqualTo("email"));
  }

  @Test
  void naoDesativaOUltimoFinanceiroAtivo() {
    semOutrosFinanceiros();
    Usuario unico =
        servico.criar(
            new DadosUsuario("unico.fin@condominio.com", "Único", Perfil.FINANCEIRO, true));

    assertThatThrownBy(() ->
            servico.alterar(
                unico.getId(),
                new DadosUsuario("unico.fin@condominio.com", "Único", Perfil.FINANCEIRO, false)))
        .isInstanceOfSatisfying(
            CampoInvalidoException.class, e -> assertThat(e.getCampo()).isEqualTo("ativo"));
  }

  @Test
  void desativaFinanceiroQuandoOutroAindaEstaAtivo() {
    semOutrosFinanceiros();
    Usuario primeiro =
        servico.criar(
            new DadosUsuario("primeiro.fin@condominio.com", "Primeiro", Perfil.FINANCEIRO, true));
    servico.criar(
        new DadosUsuario("segundo.fin@condominio.com", "Segundo", Perfil.FINANCEIRO, true));

    Usuario desativado =
        servico.alterar(
            primeiro.getId(),
            new DadosUsuario("primeiro.fin@condominio.com", "Primeiro", Perfil.FINANCEIRO, false));

    assertThat(desativado.isAtivo()).isFalse();
  }

  @Test
  void naoTrocaOPerfilDoUltimoFinanceiroAtivo() {
    semOutrosFinanceiros();
    Usuario unico =
        servico.criar(
            new DadosUsuario("troca.fin@condominio.com", "Troca", Perfil.FINANCEIRO, true));

    assertThatThrownBy(() ->
            servico.alterar(
                unico.getId(),
                new DadosUsuario("troca.fin@condominio.com", "Troca", Perfil.SINDICO, true)))
        .isInstanceOf(CampoInvalidoException.class);
  }

  @Test
  void sindicoNaoGerenciaUsuarios() {
    usuarioAtual.definir(Usuario.novo("sind-usr@condominio.com", "Síndico", Perfil.SINDICO));

    assertThatThrownBy(() -> servico.listar()).isInstanceOf(AcessoNegadoException.class);
  }
}
