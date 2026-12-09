package br.com.condominio.financeiro.carga;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixo;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixoConfig;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Testes web e de permissão da tela de carga (FIN-022). */
@AutoConfigureMockMvc
@Import(UsuarioAtualFixoConfig.class)
class CargaWebTest extends IntegracaoTest {

  @Autowired MockMvc mvc;
  @Autowired UsuarioAtualFixo usuarioAtual;
  @Autowired JdbcTemplate jdbc;

  @BeforeEach
  void semPerfilDefinido() {
    usuarioAtual.limpar();
  }

  @ParameterizedTest
  @EnumSource(
      value = Perfil.class,
      names = {"LANCADOR", "SINDICO", "REVISOR"})
  void perfisSemPermissaoRecebemAcessoNegadoNaTelaENaExecucao(Perfil perfil) throws Exception {
    usuarioAtual.definir(
        Usuario.novo(perfil.name().toLowerCase() + "-carga@condominio.com", "Teste", perfil));

    mvc.perform(get("/admin/carga")).andExpect(status().isForbidden());
    mvc.perform(post("/admin/carga")).andExpect(status().isForbidden());
  }

  @Test
  void lancadorNaoVeLinkDeCargaNoMenu() throws Exception {
    usuarioAtual.definir(
        Usuario.novo("lanc-menu-carga@condominio.com", "Lançador", Perfil.LANCADOR));

    var resposta = mvc.perform(get("/cadastros/categorias")).andExpect(status().isOk()).andReturn();

    assertThat(resposta.getResponse().getContentAsString()).doesNotContain("/admin/carga");
  }

  @Test
  void financeiroAbreATelaDeCargaEVeBotaoDeExecucao() throws Exception {
    usuarioAtual.definir(
        Usuario.novo("fin-carga-get@condominio.com", "Financeiro", Perfil.FINANCEIRO));

    var resposta = mvc.perform(get("/admin/carga")).andExpect(status().isOk()).andReturn();
    String html = resposta.getResponse().getContentAsString();

    assertThat(html).contains("Carga inicial");
    assertThat(html).contains("Executar carga");
    assertThat(html)
        .contains(
            "categorias, fornecedores, contratos, alcadas, contas, despesas, transferencias_migradas");
  }

  @Test
  @Transactional
  void financeiroExecutaCargaEVeResumoDeCriadosIgnoradosEErrosPorLinha() throws Exception {
    assumeTrue(
        Files.exists(Path.of("dados", "categorias.csv"))
            && Files.exists(Path.of("dados", "fornecedores.csv"))
            && Files.exists(Path.of("dados", "contratos.csv"))
            && Files.exists(Path.of("dados", "alcadas.csv")),
        "dados/ não está no disco (ele fica fora do Git).");

    limparCadastrosNaTransacao();
    usuarioAtual.definir(
        Usuario.novo("fin-carga-post@condominio.com", "Financeiro", Perfil.FINANCEIRO));

    var primeiraExecucao =
        mvc.perform(post("/admin/carga"))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/admin/carga"))
            .andReturn();

    ResultadoCarga resultado1 = (ResultadoCarga) primeiraExecucao.getFlashMap().get("resultado");
    assertThat(resultado1).isNotNull();
    assertThat(resultado1.totalCriados()).isEqualTo(666);
    assertThat(resultado1.totalIgnorados()).isZero();
    assertThat(resultado1.totalErros()).isEqualTo(1);

    var tela1 =
        mvc.perform(get("/admin/carga").flashAttrs(primeiraExecucao.getFlashMap()))
            .andExpect(status().isOk())
            .andReturn();
    String html1 = tela1.getResponse().getContentAsString();
    assertThat(html1).contains("Erros por linha");
    assertThat(html1).contains("00.421.981/0001-00");
    assertThat(html1).contains("666");
    // Só a mensagem que corresponde ao resultado (antes as duas apareciam juntas).
    assertThat(html1).contains("Carga concluída com ocorrências.");
    assertThat(html1).doesNotContain("Carga concluída sem erros.");

    // Segunda execução pela tela: tudo ignorado, zero erros.
    var segundaExecucao =
        mvc.perform(post("/admin/carga"))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/admin/carga"))
            .andReturn();

    ResultadoCarga resultado2 = (ResultadoCarga) segundaExecucao.getFlashMap().get("resultado");
    assertThat(resultado2).isNotNull();
    assertThat(resultado2.totalCriados()).isZero();
    assertThat(resultado2.totalIgnorados()).isEqualTo(666);
    assertThat(resultado2.totalErros()).isZero();

    var tela2 =
        mvc.perform(get("/admin/carga").flashAttrs(segundaExecucao.getFlashMap()))
            .andExpect(status().isOk())
            .andReturn();
    String html2 = tela2.getResponse().getContentAsString();
    assertThat(html2).contains("Carga concluída sem erros.");
    assertThat(html2).doesNotContain("Carga concluída com ocorrências.");
  }

  @Test
  void falhaDeLeituraDeArquivoViraErroNoResumoSemDerrubarAsOutrasEtapas() {
    UsuarioAtualFixo atual = new UsuarioAtualFixo();
    atual.definir(Usuario.novo("fin-erro-carga@condominio.com", "Financeiro", Perfil.FINANCEIRO));
    ImportadorCarga falho =
        new ImportadorCarga() {
          @Override
          public String nome() {
            return "quebrado";
          }

          @Override
          public ResumoImportacao importar() {
            throw new UncheckedIOException("Arquivo ausente.", new IOException());
          }
        };
    ImportadorCarga ok =
        new ImportadorCarga() {
          @Override
          public String nome() {
            return "contas";
          }

          @Override
          public ResumoImportacao importar() {
            return new ResumoImportacao(3, 0, List.of());
          }
        };

    CargaService servico = new CargaService(List.of(falho, ok), new VerificadorPerfil(atual));
    ResultadoCarga resultado = servico.executar();

    assertThat(resultado.temErros()).isTrue();
    assertThat(resultado.totalCriados()).isEqualTo(3);
    assertThat(resultado.totalErros()).isEqualTo(1);
    assertThat(resultado.itens().get(0).erros()).containsExactly("Arquivo ausente.");
  }

  private void limparCadastrosNaTransacao() {
    jdbc.execute("DELETE FROM alerta");
    jdbc.execute("DELETE FROM comprovante");
    jdbc.execute("DELETE FROM despesa");
    jdbc.execute("DELETE FROM transferencia_interna");
    jdbc.execute("DELETE FROM contrato");
    jdbc.execute("DELETE FROM orcamento");
    jdbc.execute("DELETE FROM fornecedor");
    jdbc.execute("DELETE FROM categoria");
    jdbc.execute("DELETE FROM alcada");
    jdbc.execute("DELETE FROM conta");
  }
}
