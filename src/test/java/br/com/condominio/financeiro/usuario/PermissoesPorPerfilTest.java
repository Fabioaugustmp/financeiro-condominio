package br.com.condominio.financeiro.usuario;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.comum.AcessoNegadoException;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

/**
 * Matriz perfil × ação (ESPECIFICACAO, seção 1). A tabela abaixo é escrita à mão a partir da
 * especificação, separada da enumeração {@link Acao}: se alguém trocar a permissão de uma ação no
 * código, este teste falha.
 */
@Import(UsuarioAtualFixoConfig.class)
class PermissoesPorPerfilTest extends IntegracaoTest {

  private static final Map<Perfil, Set<Acao>> PERMITIDO = new EnumMap<>(Perfil.class);

  static {
    PERMITIDO.put(
        Perfil.LANCADOR,
        EnumSet.of(
            Acao.VISUALIZAR,
            Acao.LANCAR_DESPESA,
            Acao.LANCAR_ENTRADA,
            Acao.MARCAR_DESPESA_PAGA,
            Acao.PROPOR_FORNECEDOR,
            Acao.CANCELAR_DESPESA,
            Acao.RESPONDER_ALERTA));
    PERMITIDO.put(
        Perfil.FINANCEIRO,
        EnumSet.of(
            Acao.VISUALIZAR,
            Acao.CANCELAR_DESPESA,
            Acao.APROVAR_DESPESA,
            Acao.RESPONDER_ALERTA,
            Acao.EDITAR_CADASTROS,
            Acao.IMPORTAR_EXTRATO,
            Acao.CONCILIAR,
            Acao.FECHAR_MES,
            Acao.VER_RELATORIOS));
    PERMITIDO.put(
        Perfil.SINDICO,
        EnumSet.of(
            Acao.VISUALIZAR, Acao.APROVAR_DESPESA, Acao.RESPONDER_ALERTA, Acao.VER_RELATORIOS));
    PERMITIDO.put(
        Perfil.REVISOR,
        EnumSet.of(
            Acao.VISUALIZAR, Acao.COMENTAR_DESPESA, Acao.ASSINAR_FECHAMENTO, Acao.VER_RELATORIOS));
    PERMITIDO.put(
        Perfil.ADMIN, EnumSet.of(Acao.VISUALIZAR, Acao.EDITAR_CADASTROS, Acao.VER_RELATORIOS));
  }

  @Autowired UsuarioAtualFixo usuarioAtual;
  @Autowired VerificadorPerfil verificador;

  @BeforeEach
  void semUsuarioDefinido() {
    usuarioAtual.limpar();
  }

  static Stream<Arguments> combinacoesPerfilAcao() {
    return Stream.of(Perfil.values())
        .flatMap(perfil ->
            Stream.of(Acao.values())
                .map(acao -> Arguments.of(perfil, acao, PERMITIDO.get(perfil).contains(acao))));
  }

  @ParameterizedTest(name = "{0} pode {1}? {2}")
  @MethodSource("combinacoesPerfilAcao")
  void permissaoSegueAMatrizDaEspecificacao(Perfil perfil, Acao acao, boolean esperado) {
    usuarioAtual.definir(
        Usuario.novo(perfil.name().toLowerCase() + "@condominio.com", "Teste", perfil));

    assertThat(verificador.pode(acao)).isEqualTo(esperado);
    if (esperado) {
      assertThatCode(() -> verificador.exigirAcao(acao)).doesNotThrowAnyException();
    } else {
      assertThatThrownBy(() -> verificador.exigirAcao(acao))
          .isInstanceOf(AcessoNegadoException.class);
    }
  }

  @ParameterizedTest(name = "sem usuário, {0} não é permitida")
  @MethodSource("todasAsAcoes")
  void semUsuarioNenhumaAcaoEhPermitida(Acao acao) {
    assertThat(verificador.pode(acao)).isFalse();
    assertThatThrownBy(() -> verificador.exigirAcao(acao))
        .isInstanceOf(UsuarioNaoEscolhidoException.class);
  }

  static Stream<Acao> todasAsAcoes() {
    return Stream.of(Acao.values());
  }
}
