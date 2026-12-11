package br.com.condominio.financeiro.navegacao;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.condominio.financeiro.usuario.Perfil;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/** Menu agrupado por perfil (FIN-091), com a matriz de {@code Acao}. */
class MenuNavegacaoTest {

  private final MenuNavegacao navegacao = new MenuNavegacao(new MockEnvironment());

  @Test
  void lancadorVeLancamentoEPagamentoSemBancoNemPrestacaoDeContas() {
    MenuVisivel menu = navegacao.para(Perfil.LANCADOR);

    assertThat(grupos(menu)).containsExactly("", "Despesas", "Banco", "");
    assertThat(itens(menu, "Despesas"))
        .containsExactly("Lista de despesas", "Nova despesa", "A pagar", "Alertas");
    assertThat(itens(menu, "Banco")).containsExactly("Entradas", "Transferências");
    assertThat(atalhos(menu)).containsExactly("Início", "Nova", "Pagar", "Despesas");
    assertThat(menu.administracao()).isEmpty();
  }

  @Test
  void financeiroVeAprovacaoBancoFechamentoEAdministracao() {
    MenuVisivel menu = navegacao.para(Perfil.FINANCEIRO);

    assertThat(grupos(menu)).containsExactly("", "Despesas", "Banco", "Prestação de contas", "");
    assertThat(itens(menu, "Despesas"))
        .containsExactly("Lista de despesas", "A aprovar", "Alertas");
    assertThat(itens(menu, "Banco"))
        .containsExactly("Extrato", "Conciliação", "Entradas", "Transferências");
    assertThat(itens(menu, "Prestação de contas")).containsExactly("Fechamento", "Relatórios");
    assertThat(atalhos(menu)).containsExactly("Início", "Aprovar", "Conciliar", "Fechamento");
    assertThat(rotulos(menu.administracao()))
        .containsExactly("Usuários", "Espelho na planilha", "Carga inicial");
  }

  @Test
  void revisorVeFechamentoERelatoriosSemAprovarNemBanco() {
    MenuVisivel menu = navegacao.para(Perfil.REVISOR);

    assertThat(itens(menu, "Despesas")).containsExactly("Lista de despesas", "Alertas");
    assertThat(itens(menu, "Banco")).containsExactly("Entradas", "Transferências");
    assertThat(itens(menu, "Prestação de contas")).containsExactly("Fechamento", "Relatórios");
    assertThat(atalhos(menu)).containsExactly("Início", "Fechamento", "Despesas", "Relatórios");
  }

  @Test
  void adminVeAdministracaoERelatoriosSemOperarDespesas() {
    MenuVisivel menu = navegacao.para(Perfil.ADMIN);

    assertThat(itens(menu, "Despesas")).containsExactly("Lista de despesas", "Alertas");
    assertThat(itens(menu, "Prestação de contas")).containsExactly("Relatórios");
    assertThat(rotulos(menu.administracao()))
        .containsExactly("Usuários", "Espelho na planilha", "Carga inicial");
  }

  @Test
  void todosOsPerfisVeemTodosOsCadastros() {
    for (Perfil perfil : Perfil.values()) {
      assertThat(rotulos(navegacao.para(perfil).cadastros()))
          .containsExactly(
              "Categorias", "Fornecedores", "Contas", "Contratos", "Orçamento", "Alçada");
    }
  }

  @Test
  void maisFicaMarcadoQuandoAPaginaAtualNaoEUmAtalho() {
    MenuVisivel menu = navegacao.para(Perfil.FINANCEIRO);

    assertThat(menu.atalhoAtivo("a-aprovar")).isTrue();
    assertThat(menu.atalhoAtivo("fornecedores")).isFalse();
  }

  @Test
  void semUsuarioOMenuFicaVazio() {
    assertThat(navegacao.para(null)).isEqualTo(MenuVisivel.VAZIO);
  }

  @Test
  void componentesSoAparecemNoPerfilLocal() {
    MockEnvironment ambienteLocal = new MockEnvironment();
    ambienteLocal.setActiveProfiles("local");

    assertThat(rotulos(navegacao.para(Perfil.LANCADOR).administracao())).isEmpty();
    assertThat(rotulos(new MenuNavegacao(ambienteLocal).para(Perfil.LANCADOR).administracao()))
        .containsExactly("Componentes");
  }

  @Test
  void itemDeCadastrosFicaAtivoEmQualquerTelaDeCadastro() {
    ItemMenu cadastros = item(navegacao.para(Perfil.SINDICO), "Cadastros");

    assertThat(cadastros.ativo("cadastros")).isTrue();
    assertThat(cadastros.ativo("fornecedores")).isTrue();
    assertThat(cadastros.ativo("alcada")).isTrue();
    assertThat(cadastros.ativo("despesas")).isFalse();
    assertThat(cadastros.ativo(null)).isFalse();
  }

  private static List<String> grupos(MenuVisivel menu) {
    return menu.grupos().stream().map(g -> g.rotulo() == null ? "" : g.rotulo()).toList();
  }

  private static List<String> itens(MenuVisivel menu, String grupo) {
    return menu.grupos().stream()
        .filter(g -> grupo.equals(g.rotulo()))
        .findFirst()
        .map(g -> rotulos(g.itens()))
        .orElse(List.of());
  }

  private static ItemMenu item(MenuVisivel menu, String rotulo) {
    return menu.grupos().stream()
        .flatMap(g -> g.itens().stream())
        .filter(i -> i.rotulo().equals(rotulo))
        .findFirst()
        .orElseThrow();
  }

  private static List<String> atalhos(MenuVisivel menu) {
    return menu.atalhos().stream().map(ItemMenu::rotuloCurto).toList();
  }

  private static List<String> rotulos(List<ItemMenu> itens) {
    return itens.stream().map(ItemMenu::rotulo).toList();
  }
}
