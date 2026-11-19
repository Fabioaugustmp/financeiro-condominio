package br.com.condominio.financeiro.usuario;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.condominio.financeiro.IntegracaoTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

@Import(UsuarioAtualFixoConfig.class)
class UsuarioEmUsoServiceTest extends IntegracaoTest {

  @Autowired UsuarioAtualFixo usuarioAtual;
  @Autowired UsuarioRepository usuarios;

  @BeforeEach
  void limpaUsuarioDoCenario() {
    usuarioAtual.limpar();
  }

  @Test
  void semUsuarioDefinidoObterLancaERedirecionaParaEscolha() {
    assertThatThrownBy(() -> usuarioAtual.obter()).isInstanceOf(UsuarioNaoEscolhidoException.class);
  }

  @Test
  void perfilVemDoUsuarioDoCenario() {
    Usuario sindico =
        usuarios.saveAndFlush(Usuario.novo("sind-fixo@condominio.com", "Síndico", Perfil.SINDICO));

    usuarioAtual.definir(sindico);

    assertThat(usuarioAtual.perfil()).isEqualTo(Perfil.SINDICO);
    assertThat(usuarioAtual.obter().getEmail()).isEqualTo("sind-fixo@condominio.com");
  }
}
