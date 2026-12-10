package br.com.condominio.financeiro.cadastro.fornecedor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixo;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixoConfig;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Testes da visualização do histórico Envers no cadastro de fornecedores (Pronto da fase 1). Não
 * usa {@code @Transactional} na classe para que as revisões do Envers sejam gravadas no commit.
 */
@AutoConfigureMockMvc
@Import(UsuarioAtualFixoConfig.class)
class FornecedorHistoricoWebTest extends IntegracaoTest {

  @Autowired MockMvc mvc;
  @Autowired FornecedorService servico;
  @Autowired UsuarioAtualFixo usuarioAtual;

  @BeforeEach
  void semPerfilDefinido() {
    usuarioAtual.limpar();
  }

  @Test
  void historicoEnversApareceNaTelaDeHistoricoENaEdicaoComAutoresCorretos() throws Exception {
    usuarioAtual.definir(Usuario.novo("lanc-hist@condominio.com", "Lançador", Perfil.LANCADOR));
    Fornecedor criado =
        servico.criar(
            new FornecedorDados(
                "Fornecedor Historico Envers Teste", null, TipoFornecedor.PJ, null, null, null));

    usuarioAtual.definir(Usuario.novo("fin-hist@condominio.com", "Financeiro", Perfil.FINANCEIRO));
    servico.alterar(
        criado.getId(),
        new FornecedorDados(
            "Fornecedor Historico Envers Teste",
            "97458533000153",
            TipoFornecedor.PJ,
            null,
            "pix@hist.com",
            SituacaoFornecedor.ATIVO));

    // Serviço retorna da revisão mais recente para a mais antiga.
    List<HistoricoFornecedor> revisoes = servico.historico(criado.getId());
    assertThat(revisoes).hasSize(2);
    assertThat(revisoes.get(0).autor()).isEqualTo("fin-hist@condominio.com");
    assertThat(revisoes.get(0).acao()).isEqualTo("Alterado");
    assertThat(revisoes.get(0).situacao()).isEqualTo(SituacaoFornecedor.ATIVO);
    assertThat(revisoes.get(1).autor()).isEqualTo("lanc-hist@condominio.com");
    assertThat(revisoes.get(1).acao()).isEqualTo("Criado");
    assertThat(revisoes.get(1).situacao()).isEqualTo(SituacaoFornecedor.PENDENTE);

    // REVISOR (somente leitura) vê o link na lista e acessa a tela de histórico.
    usuarioAtual.definir(Usuario.novo("rev-hist@condominio.com", "Revisor", Perfil.REVISOR));
    // Busca pelo documento: o fornecedor pode não estar na primeira página da lista (FIN-101).
    var lista =
        mvc.perform(get("/cadastros/fornecedores").param("q", "97458533000153"))
            .andExpect(status().isOk())
            .andReturn();
    assertThat(lista.getResponse().getContentAsString())
        .contains("/cadastros/fornecedores/" + criado.getId() + "/historico");

    var paginaHistorico =
        mvc.perform(get("/cadastros/fornecedores/{id}/historico", criado.getId()))
            .andExpect(status().isOk())
            .andReturn();
    String htmlHistorico = paginaHistorico.getResponse().getContentAsString();
    assertThat(htmlHistorico)
        .contains("Fornecedor Historico Envers Teste")
        .contains("fin-hist@condominio.com")
        .contains("lanc-hist@condominio.com")
        .contains("Alterado")
        .contains("Criado")
        .contains("97.458.533/0001-53")
        .contains("pix@hist.com");

    // FINANCEIRO também vê o histórico direto na tela de edição.
    usuarioAtual.definir(Usuario.novo("fin-hist@condominio.com", "Financeiro", Perfil.FINANCEIRO));
    var paginaEdicao =
        mvc.perform(get("/cadastros/fornecedores/{id}/editar", criado.getId()))
            .andExpect(status().isOk())
            .andReturn();
    assertThat(paginaEdicao.getResponse().getContentAsString())
        .contains("Histórico de alterações")
        .contains("fin-hist@condominio.com")
        .contains("lanc-hist@condominio.com")
        // FIN-099: ficha com a situação e sem aviso de documento, que já foi informado.
        .contains("2 registros")
        .contains(">Ativo<")
        .doesNotContain("CNPJ ou CPF não informado");
  }

  @Test
  void fichaDeFornecedorSemDocumentoMostraPendencia() throws Exception {
    usuarioAtual.definir(Usuario.novo("fin-pend@condominio.com", "Financeiro", Perfil.FINANCEIRO));
    Fornecedor semDocumento =
        servico.criar(
            new FornecedorDados(
                "Fornecedor Sem Documento FIN-099", null, TipoFornecedor.PJ, null, null, null));

    var pagina =
        mvc.perform(get("/cadastros/fornecedores/{id}/editar", semDocumento.getId()))
            .andExpect(status().isOk())
            .andReturn();
    assertThat(pagina.getResponse().getContentAsString())
        .contains("Fornecedor Sem Documento FIN-099")
        .contains("CNPJ ou CPF não informado")
        .contains("Pendente: informe o CNPJ ou CPF");
  }

  @Test
  void historicoDeFornecedorInexistenteRetornaNaoEncontrado() throws Exception {
    usuarioAtual.definir(Usuario.novo("rev-404@condominio.com", "Revisor", Perfil.REVISOR));

    mvc.perform(get("/cadastros/fornecedores/999999/historico")).andExpect(status().isNotFound());
  }
}
