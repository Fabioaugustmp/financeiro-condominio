package br.com.condominio.financeiro.cadastro.fornecedor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.cadastro.categoria.CategoriaDados;
import br.com.condominio.financeiro.cadastro.categoria.CategoriaService;
import br.com.condominio.financeiro.cadastro.categoria.GrupoCategoria;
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
class FornecedorServiceTest extends IntegracaoTest {

  @Autowired FornecedorService servico;
  @Autowired CategoriaService categorias;
  @Autowired UsuarioAtualFixo usuarioAtual;

  @BeforeEach
  void semUsuario() {
    usuarioAtual.limpar();
  }

  private void comPerfil(Perfil perfil) {
    usuarioAtual.definir(
        Usuario.novo(perfil.name().toLowerCase() + "-forn@condominio.com", "Teste", perfil));
  }

  private static FornecedorDados dados(String nome, String documento) {
    return new FornecedorDados(nome, documento, TipoFornecedor.PJ, null, null, null);
  }

  @Test
  void lancadorPropoeFornecedorQueNascePendente() {
    comPerfil(Perfil.LANCADOR);

    Fornecedor proposto =
        servico.criar(
            new FornecedorDados(
                "Ferragens Prop",
                "97458533000153",
                TipoFornecedor.PJ,
                null,
                null,
                SituacaoFornecedor.ATIVO));

    assertThat(proposto.getSituacao()).isEqualTo(SituacaoFornecedor.PENDENTE);
    assertThat(proposto.getDocumento()).isEqualTo("97458533000153");
  }

  @Test
  void financeiroCadastraComASituacaoEscolhidaEEdita() {
    comPerfil(Perfil.FINANCEIRO);
    Fornecedor criado =
        servico.criar(
            new FornecedorDados(
                "Elevadores Teste", null, TipoFornecedor.PJ, null, null, SituacaoFornecedor.ATIVO));

    Fornecedor editado =
        servico.alterar(
            criado.getId(),
            new FornecedorDados(
                "Elevadores Teste",
                "97458533000153",
                TipoFornecedor.PJ,
                null,
                "chave@pix",
                SituacaoFornecedor.INATIVO));

    assertThat(editado.getSituacao()).isEqualTo(SituacaoFornecedor.INATIVO);
    assertThat(editado.getChavePix()).isEqualTo("chave@pix");
  }

  @Test
  void documentoVazioFicaNuloEAparecePeloFiltroSemDocumento() {
    comPerfil(Perfil.FINANCEIRO);
    servico.criar(dados("Sem Documento Teste", ""));

    assertThat(servico.listar("Sem Documento Teste", true))
        .extracting(Fornecedor::getNome)
        .containsExactly("Sem Documento Teste");
    assertThat(servico.listar("Sem Documento Teste", true).get(0).getDocumento()).isNull();
  }

  @Test
  void documentoInvalidoEhRecusadoNoCampoDocumento() {
    comPerfil(Perfil.FINANCEIRO);

    assertThatThrownBy(() -> servico.criar(dados("Doc Errado Teste", "97458533000154")))
        .isInstanceOfSatisfying(
            CampoInvalidoException.class, e -> assertThat(e.getCampo()).isEqualTo("documento"));
  }

  @Test
  void nomeDuplicadoIgnorandoMaiusculasEhRecusadoNoCampoNome() {
    comPerfil(Perfil.FINANCEIRO);
    servico.criar(dados("Limpeza Forte Teste", null));

    assertThatThrownBy(() -> servico.criar(dados("LIMPEZA FORTE TESTE", null)))
        .isInstanceOfSatisfying(
            CampoInvalidoException.class, e -> assertThat(e.getCampo()).isEqualTo("nome"));
  }

  @Test
  void categoriaPadraoInexistenteEhRecusada() {
    comPerfil(Perfil.FINANCEIRO);

    assertThatThrownBy(() ->
            servico.criar(
                new FornecedorDados(
                    "Categoria Errada Teste",
                    null,
                    TipoFornecedor.PJ,
                    999999L,
                    null,
                    SituacaoFornecedor.ATIVO)))
        .isInstanceOfSatisfying(
            CampoInvalidoException.class,
            e -> assertThat(e.getCampo()).isEqualTo("categoriaPadraoId"));
  }

  @Test
  void categoriaPadraoExistenteEhGravada() {
    comPerfil(Perfil.FINANCEIRO);
    Long categoriaId =
        categorias
            .criar(
                new CategoriaDados("Fornecedor Cat Teste", GrupoCategoria.MANUTENCAO, false, true))
            .getId();

    Fornecedor f =
        servico.criar(
            new FornecedorDados(
                "Com Categoria Teste",
                null,
                TipoFornecedor.PJ,
                categoriaId,
                null,
                SituacaoFornecedor.ATIVO));

    assertThat(f.getCategoriaPadrao().getId()).isEqualTo(categoriaId);
  }

  @Test
  void lancadorNaoEditaFornecedorExistente() {
    comPerfil(Perfil.FINANCEIRO);
    Fornecedor f = servico.criar(dados("Nao Edita Teste", null));
    comPerfil(Perfil.LANCADOR);

    assertThatThrownBy(() -> servico.alterar(f.getId(), dados("Nao Edita Teste", null)))
        .isInstanceOf(AcessoNegadoException.class);
  }

  @Test
  void sindicoNaoPropoeNemEdita() {
    comPerfil(Perfil.SINDICO);

    assertThatThrownBy(() -> servico.criar(dados("Sindico Nao Teste", null)))
        .isInstanceOf(AcessoNegadoException.class);
  }
}
