package br.com.condominio.financeiro.cadastro.categoria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.comum.AcessoNegadoException;
import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixo;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixoConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

@Import(UsuarioAtualFixoConfig.class)
class CategoriaServiceTest extends IntegracaoTest {

  @Autowired CategoriaService servico;
  @Autowired UsuarioAtualFixo usuarioAtual;

  @BeforeEach
  void comFinanceiro() {
    usuarioAtual.definir(Usuario.novo("fin-cat@condominio.com", "Financeiro", Perfil.FINANCEIRO));
  }

  @Test
  void financeiroCriaECadastraACategoria() {
    Categoria criada =
        servico.criar(new CategoriaDados("Dedetização", GrupoCategoria.MANUTENCAO, false, true));

    assertThat(criada.getId()).isNotNull();
    assertThat(servico.listar("dedetiza")).extracting(Categoria::getNome).contains("Dedetização");
  }

  @Test
  void nomeDuplicadoIgnorandoMaiusculasMostraErroNoCampoNome() {
    servico.criar(new CategoriaDados("Seguro predial", GrupoCategoria.ORDINARIA, false, true));

    assertThatThrownBy(() ->
            servico.criar(
                new CategoriaDados("SEGURO PREDIAL", GrupoCategoria.ORDINARIA, false, true)))
        .isInstanceOfSatisfying(
            CampoInvalidoException.class,
            e -> {
              assertThat(e.getCampo()).isEqualTo("nome");
              assertThat(e.getMessage()).isEqualTo("Já existe uma categoria com este nome.");
            });
  }

  @Test
  void alteracaoPodeManterOProprioNomeMasNaoUsarOdeOutra() {
    Categoria a =
        servico.criar(new CategoriaDados("Jardinagem", GrupoCategoria.ORDINARIA, false, true));
    servico.criar(new CategoriaDados("Piscina", GrupoCategoria.MANUTENCAO, false, true));

    assertThatCode(() ->
            servico.alterar(
                a.getId(), new CategoriaDados("Jardinagem", GrupoCategoria.OBRA, true, true)))
        .doesNotThrowAnyException();

    assertThatThrownBy(() ->
            servico.alterar(
                a.getId(), new CategoriaDados("piscina", GrupoCategoria.OBRA, true, true)))
        .isInstanceOf(CampoInvalidoException.class);
  }

  @Test
  void lancadorLeAsCategoriasMasNaoEdita() {
    servico.criar(new CategoriaDados("Limpeza", GrupoCategoria.ORDINARIA, false, true));
    usuarioAtual.definir(Usuario.novo("lanc-cat@condominio.com", "Lançador", Perfil.LANCADOR));

    assertThat(servico.listar(null)).isNotEmpty();
    assertThatThrownBy(
            () -> servico.criar(new CategoriaDados("Outra", GrupoCategoria.ORDINARIA, false, true)))
        .isInstanceOf(AcessoNegadoException.class);
  }

  @Test
  void sindicoNaoEditaCadastro() {
    usuarioAtual.definir(Usuario.novo("sind-cat@condominio.com", "Síndico", Perfil.SINDICO));

    assertThatThrownBy(() ->
            servico.criar(new CategoriaDados("Elevador", GrupoCategoria.MANUTENCAO, false, true)))
        .isInstanceOf(AcessoNegadoException.class);
  }
}
