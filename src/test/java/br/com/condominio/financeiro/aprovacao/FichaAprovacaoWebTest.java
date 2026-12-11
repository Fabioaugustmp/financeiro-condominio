package br.com.condominio.financeiro.aprovacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.armazenamento.ArquivoEnviado;
import br.com.condominio.financeiro.cadastro.alcada.Alcada;
import br.com.condominio.financeiro.cadastro.alcada.AlcadaRepository;
import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.categoria.CategoriaRepository;
import br.com.condominio.financeiro.cadastro.categoria.GrupoCategoria;
import br.com.condominio.financeiro.cadastro.fornecedor.Fornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorDados;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorRepository;
import br.com.condominio.financeiro.cadastro.fornecedor.SituacaoFornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.TipoFornecedor;
import br.com.condominio.financeiro.despesa.AnexoComprovante;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaDados;
import br.com.condominio.financeiro.despesa.DespesaService;
import br.com.condominio.financeiro.despesa.FormaPagamento;
import br.com.condominio.financeiro.despesa.OrigemRecurso;
import br.com.condominio.financeiro.despesa.StatusDespesa;
import br.com.condominio.financeiro.despesa.TipoComprovante;
import br.com.condominio.financeiro.despesa.TipoGasto;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixo;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixoConfig;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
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
 * Testes da FIN-042: aprovar e recusar na ficha via HTMX, linha do tempo de aprovações e ausência
 * dos botões para quem lançou a despesa.
 */
@AutoConfigureMockMvc
@Import(UsuarioAtualFixoConfig.class)
@Transactional
class FichaAprovacaoWebTest extends IntegracaoTest {

  private static final byte[] PDF = "%PDF-1.4\n% fin042\n".getBytes(StandardCharsets.US_ASCII);

  @Autowired MockMvc mvc;
  @Autowired DespesaService despesaService;
  @Autowired AlcadaRepository alcadas;
  @Autowired FornecedorRepository fornecedores;
  @Autowired CategoriaRepository categorias;
  @Autowired UsuarioRepository usuarios;
  @Autowired UsuarioAtualFixo usuarioAtual;
  @Autowired JdbcTemplate jdbc;

  @PersistenceContext EntityManager em;

  private Usuario lancador;
  private Usuario financeiro;
  private Usuario sindico;
  private Categoria categoria;
  private Fornecedor fornecedor;

  @BeforeEach
  void preparar() {
    jdbc.execute("DELETE FROM alcada");
    alcadas.save(
        Alcada.nova(
            new BigDecimal("2000.00"),
            new BigDecimal("20000.00"),
            LocalDate.of(2025, 1, 1),
            null,
            null));
    lancador = usuarios.save(Usuario.novo("lanc-042@condominio.com", "Lançador", Perfil.LANCADOR));
    financeiro =
        usuarios.save(Usuario.novo("fin-042@condominio.com", "Financeiro", Perfil.FINANCEIRO));
    sindico = usuarios.save(Usuario.novo("sind-042@condominio.com", "Síndico", Perfil.SINDICO));
    categoria =
        categorias.save(Categoria.nova("Categoria FIN042", GrupoCategoria.MANUTENCAO, false));
    fornecedor =
        fornecedores.save(
            Fornecedor.novo(
                new FornecedorDados(
                    "Fornecedor FIN042 LTDA",
                    "97458533000153",
                    TipoFornecedor.PJ,
                    categoria.getId(),
                    null,
                    SituacaoFornecedor.ATIVO),
                categoria,
                SituacaoFornecedor.ATIVO));
  }

  @Test
  void fluxoDeDuasAprovacoesNaFichaViaHtmxEBotoesOcultosParaQuemLancou() throws Exception {
    Despesa despesa = lancar("NF-042-1", new BigDecimal("4200.00"));

    // Quem lançou não vê os botões de aprovar nem de recusar na ficha.
    usuarioAtual.definir(lancador);
    var fichaLancador =
        mvc.perform(get("/despesas/{id}", despesa.getId())).andExpect(status().isOk()).andReturn();
    assertThat(fichaLancador.getResponse().getContentAsString())
        .doesNotContain("Aprovar despesa")
        .doesNotContain("Confirmar recusa");

    // Mesmo se o lançador tivesse perfil FINANCEIRO, os botões continuam ocultos.
    em.flush();
    jdbc.update(
        "UPDATE despesa SET lancado_por_id = ? WHERE id = ?", financeiro.getId(), despesa.getId());
    em.clear();
    usuarioAtual.definir(financeiro);
    var fichaMesmoAutor =
        mvc.perform(get("/despesas/{id}", despesa.getId())).andExpect(status().isOk()).andReturn();
    assertThat(fichaMesmoAutor.getResponse().getContentAsString())
        .doesNotContain("Aprovar despesa");

    // Restaura lançador original.
    jdbc.update(
        "UPDATE despesa SET lancado_por_id = ? WHERE id = ?", lancador.getId(), despesa.getId());
    em.clear();

    // FINANCEIRO vê o botão e aprova via HTMX -> fragmento atualizado com "1 de 2" e linha do
    // tempo.
    usuarioAtual.definir(financeiro);
    var fichaFin =
        mvc.perform(get("/despesas/{id}", despesa.getId())).andExpect(status().isOk()).andReturn();
    assertThat(fichaFin.getResponse().getContentAsString()).contains("Aprovar despesa");

    var respFin =
        mvc.perform(post("/despesas/{id}/aprovar", despesa.getId()).header("HX-Request", "true"))
            .andExpect(status().isOk())
            .andReturn();
    assertThat(respFin.getResponse().getContentAsString())
        .doesNotContain("<html")
        .contains("1 de 2")
        .contains("Financeiro")
        .doesNotContain("Aprovar despesa")
        // FIN-094: a 2ª aprovação aparece como aguardando e a situação do cabeçalho é trocada
        // fora do bloco (hx-swap-oob).
        .contains("2ª aprovação")
        .contains("id=\"situacao-despesa\" hx-swap-oob=\"true\"")
        .contains("Aguardando 1 de 2");

    // Ficha com aprovação parcial: cabeçalho "Aguardando 1 de 2" e botão para o SÍNDICO.
    usuarioAtual.definir(sindico);
    var fichaParcial =
        mvc.perform(get("/despesas/{id}", despesa.getId())).andExpect(status().isOk()).andReturn();
    assertThat(fichaParcial.getResponse().getContentAsString())
        .contains("Aguardando 1 de 2")
        .contains("2ª aprovação")
        .contains("Aprovar despesa")
        .doesNotContain("hx-swap-oob");

    // SÍNDICO aprova via HTMX -> "2 de 2", status Aprovada e ambos na linha do tempo.
    usuarioAtual.definir(sindico);
    var respSind =
        mvc.perform(post("/despesas/{id}/aprovar", despesa.getId()).header("HX-Request", "true"))
            .andExpect(status().isOk())
            .andReturn();
    assertThat(respSind.getResponse().getContentAsString())
        .doesNotContain("<html")
        .contains("2 de 2")
        .contains("Aprovada")
        .contains("Financeiro")
        .contains("Síndico");
    assertThat(despesaService.buscar(despesa.getId()).getStatus())
        .isEqualTo(StatusDespesa.APROVADA);
  }

  @Test
  void recusaNaFichaViaHtmxExigeMotivoERegistraLinhaDoTempo() throws Exception {
    Despesa despesa = lancar("NF-042-2", new BigDecimal("1500.00"));
    usuarioAtual.definir(financeiro);

    // Sem motivo -> devolve erro no fragmento sem recusar.
    var semMotivo =
        mvc.perform(
                post("/despesas/{id}/recusar", despesa.getId())
                    .header("HX-Request", "true")
                    .param("motivo", "  "))
            .andExpect(status().isOk())
            .andReturn();
    assertThat(semMotivo.getResponse().getContentAsString()).contains("motivo");
    assertThat(despesaService.buscar(despesa.getId()).getStatus()).isEqualTo(StatusDespesa.LANCADA);

    // Com motivo -> marca RECUSADA e exibe na linha do tempo.
    var recusada =
        mvc.perform(
                post("/despesas/{id}/recusar", despesa.getId())
                    .header("HX-Request", "true")
                    .param("motivo", "Valor diverge do orçamento aprovado."))
            .andExpect(status().isOk())
            .andReturn();
    assertThat(recusada.getResponse().getContentAsString())
        .contains("Recusada")
        .contains("Valor diverge do orçamento aprovado.")
        .doesNotContain("Aprovar despesa");
    assertThat(despesaService.buscar(despesa.getId()).getStatus())
        .isEqualTo(StatusDespesa.RECUSADA);
  }

  private Despesa lancar(String nf, BigDecimal valor) {
    usuarioAtual.definir(lancador);
    return despesaService.lancar(
        new DespesaDados(
            fornecedor.getId(),
            categoria.getId(),
            null,
            "Serviço ficha aprovação " + nf,
            LocalDate.of(2026, 10, 1),
            nf,
            LocalDate.of(2026, 10, 2),
            1,
            1,
            LocalDate.of(2026, 10, 15),
            null,
            FormaPagamento.PIX,
            null,
            OrigemRecurso.PREVISAO_ORCAMENTARIA,
            valor,
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            TipoGasto.EVENTUAL,
            null,
            List.of(
                new AnexoComprovante(
                    TipoComprovante.NF, new ArquivoEnviado("nf.pdf", PDF), null))));
  }
}
