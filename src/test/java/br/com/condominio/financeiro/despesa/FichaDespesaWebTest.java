package br.com.condominio.financeiro.despesa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.armazenamento.ArquivoEnviado;
import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.categoria.CategoriaRepository;
import br.com.condominio.financeiro.cadastro.categoria.GrupoCategoria;
import br.com.condominio.financeiro.cadastro.fornecedor.Fornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorDados;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorRepository;
import br.com.condominio.financeiro.cadastro.fornecedor.SituacaoFornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.TipoFornecedor;
import br.com.condominio.financeiro.carga.ImportadorCarga;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixo;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixoConfig;
import br.com.condominio.financeiro.usuario.UsuarioNaoEscolhidoException;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Testes da FIN-032: ficha da despesa com todos os campos, download autenticado de comprovante,
 * alertas, seção Aprovações vazia, histórico Envers recolhido e {@code achados_migracao} restrito à
 * gestão.
 */
@AutoConfigureMockMvc
@Import(UsuarioAtualFixoConfig.class)
class FichaDespesaWebTest extends IntegracaoTest {

  private static final byte[] PDF_MINIMO =
      "%PDF-1.4\n% ficha-fin032\n".getBytes(StandardCharsets.US_ASCII);

  @Autowired MockMvc mvc;
  @Autowired DespesaService servico;
  @Autowired DespesaRepository despesas;
  @Autowired FornecedorRepository fornecedores;
  @Autowired CategoriaRepository categorias;
  @Autowired UsuarioRepository usuarios;
  @Autowired List<ImportadorCarga> importadores;
  @Autowired UsuarioAtualFixo usuarioAtual;
  @Autowired JdbcTemplate jdbc;

  @BeforeEach
  void limparUsuario() {
    usuarioAtual.limpar();
  }

  @Test
  void fichaMostraTodosCamposComprovanteDownloadAlertasAprovacoesEHistoricoEnvers()
      throws Exception {
    Usuario lancador =
        usuarios.save(
            Usuario.novo("lanc-ficha032@condominio.com", "Lançador Ficha", Perfil.LANCADOR));
    usuarioAtual.definir(lancador);

    Categoria categoria =
        categorias.save(Categoria.nova("Categoria Ficha FIN032", GrupoCategoria.MANUTENCAO, false));
    Fornecedor fornecedor =
        fornecedores.save(
            Fornecedor.novo(
                new FornecedorDados(
                    "Fornecedor Ficha FIN032 LTDA",
                    "97458533000153",
                    TipoFornecedor.PJ,
                    categoria.getId(),
                    null,
                    SituacaoFornecedor.ATIVO),
                categoria,
                SituacaoFornecedor.ATIVO));

    // Lança com competência divergente na descrição para gerar alerta A05 e anexo PDF real.
    DespesaDados dados =
        new DespesaDados(
            fornecedor.getId(),
            categoria.getId(),
            null,
            "Manutenção referente a 01/2026 no bloco A",
            LocalDate.of(2026, 3, 1),
            "NF-032-1",
            LocalDate.of(2026, 3, 2),
            1,
            1,
            LocalDate.of(2026, 3, 10),
            null,
            FormaPagamento.PIX,
            null,
            OrigemRecurso.PREVISAO_ORCAMENTARIA,
            new BigDecimal("1250.00"),
            new BigDecimal("50.00"),
            BigDecimal.ZERO,
            TipoGasto.EVENTUAL,
            null,
            List.of(
                new AnexoComprovante(
                    TipoComprovante.NF, new ArquivoEnviado("nf-032.pdf", PDF_MINIMO), null)));
    Despesa criada = servico.lancar(dados);

    // Altera descrição para gerar uma segunda revisão no histórico Envers.
    DespesaDados dadosAlterados =
        new DespesaDados(
            fornecedor.getId(),
            categoria.getId(),
            null,
            "Manutenção referente a 01/2026 no bloco A (revisada)",
            LocalDate.of(2026, 3, 1),
            "NF-032-1",
            LocalDate.of(2026, 3, 2),
            1,
            1,
            LocalDate.of(2026, 3, 10),
            null,
            FormaPagamento.PIX,
            null,
            OrigemRecurso.PREVISAO_ORCAMENTARIA,
            new BigDecimal("1250.00"),
            new BigDecimal("50.00"),
            BigDecimal.ZERO,
            TipoGasto.EVENTUAL,
            null,
            List.of());
    servico.alterar(criada.getId(), dadosAlterados);

    FichaDespesa ficha = servico.ficha(criada.getId());
    assertThat(ficha.comprovantes()).hasSize(1);
    assertThat(ficha.alertas()).anyMatch(a -> "A05".equals(a.getRegra()));
    assertThat(ficha.historico()).hasSize(2);
    Long comprovanteId = ficha.comprovantes().get(0).getId();

    // REVISOR vê todos os campos, comprovante, alerta, seção Aprovações vazia e histórico Envers.
    usuarioAtual.definir(
        Usuario.novo("revisor-ficha032@condominio.com", "Revisor Ficha", Perfil.REVISOR));
    var resposta =
        mvc.perform(get("/despesas/{id}", criada.getId())).andExpect(status().isOk()).andReturn();
    String html = resposta.getResponse().getContentAsString();
    assertThat(html)
        .contains(criada.getCodigo())
        .contains("Fornecedor Ficha FIN032 LTDA")
        .contains("Categoria Ficha FIN032")
        .contains("NF-032-1")
        .contains("R$ 1.300,00")
        .contains("/comprovantes/" + comprovanteId)
        .contains("nf-032.pdf")
        .contains("A05")
        .contains("Aprovações")
        // FIN-094: alerta sem resposta na faixa do topo e detalhes em duas colunas. Sem alçada
        // cadastrada neste teste, nenhuma aprovação é exigida.
        .contains("role=\"alert\"")
        .contains("Detalhes da despesa")
        .contains("Valor líquido")
        .contains("Nenhuma aprovação registrada ainda.")
        .doesNotContain("Marcada como transferência na migração")
        .contains("<details")
        .contains("Histórico de alterações")
        .contains("lanc-ficha032@condominio.com")
        .contains("Criado")
        .contains("Alterado");

    // Download do comprovante devolve os bytes e Content-Type originais.
    var download =
        mvc.perform(get("/comprovantes/{id}", comprovanteId))
            .andExpect(status().isOk())
            .andExpect(content().contentType("application/pdf"))
            .andReturn();
    assertThat(download.getResponse().getContentAsByteArray()).isEqualTo(PDF_MINIMO);

    // Usuário sem login (público) não acessa nem a ficha nem o comprovante.
    usuarioAtual.limpar();
    mvc.perform(get("/despesas/{id}", criada.getId()))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/login"));
    mvc.perform(get("/comprovantes/{id}", comprovanteId))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/login"));
    assertThatThrownBy(() -> servico.ficha(criada.getId()))
        .isInstanceOf(UsuarioNaoEscolhidoException.class);
  }

  @Test
  @Transactional
  void fichaDeMigradoMostraAchadosMigracaoParaGestaoEBloqueiaSemLogin() throws Exception {
    assumeTrue(
        Files.exists(Path.of("dados", "despesas_migradas.csv")),
        "dados/despesas_migradas.csv não está no disco.");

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

    for (ImportadorCarga imp : importadores) {
      imp.importar();
    }

    Despesa migradaComAchado =
        despesas.findAll().stream()
            .filter(d -> d.getAchadosMigracao() != null && !d.getAchadosMigracao().isBlank())
            .findFirst()
            .orElseThrow();

    usuarioAtual.definir(
        Usuario.novo("fin-migrada032@condominio.com", "Financeiro", Perfil.FINANCEIRO));
    var resposta =
        mvc.perform(get("/despesas/{id}", migradaComAchado.getId()))
            .andExpect(status().isOk())
            .andReturn();
    assertThat(resposta.getResponse().getContentAsString())
        .contains("Notas da migração (uso interno da gestão)")
        .contains(migradaComAchado.getAchadosMigracao());

    // Sem usuário autenticado (público): bloqueado.
    usuarioAtual.limpar();
    mvc.perform(get("/despesas/{id}", migradaComAchado.getId()))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/login"));
  }

  @Test
  void fichaEComprovanteInexistentesRetornam404() throws Exception {
    usuarioAtual.definir(Usuario.novo("rev-404-032@condominio.com", "Revisor", Perfil.REVISOR));
    mvc.perform(get("/despesas/999999")).andExpect(status().isNotFound());
    mvc.perform(get("/comprovantes/999999")).andExpect(status().isNotFound());
  }
}
