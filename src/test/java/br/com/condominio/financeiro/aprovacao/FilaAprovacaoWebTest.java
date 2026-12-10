package br.com.condominio.financeiro.aprovacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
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
 * Testes da FIN-041: fila "A aprovar" com filtros (Todas, Com alerta, Acima do limite), contador "1
 * de 2", visibilidade restrita ao que o perfil pode aprovar e bloqueio ao LANCADOR.
 */
@AutoConfigureMockMvc
@Import(UsuarioAtualFixoConfig.class)
@Transactional
class FilaAprovacaoWebTest extends IntegracaoTest {

  private static final byte[] PDF = "%PDF-1.4\n% fin041\n".getBytes(StandardCharsets.US_ASCII);

  @Autowired MockMvc mvc;
  @Autowired AprovacaoService aprovacaoService;
  @Autowired DespesaService despesaService;
  @Autowired AlcadaRepository alcadas;
  @Autowired FornecedorRepository fornecedores;
  @Autowired CategoriaRepository categorias;
  @Autowired UsuarioRepository usuarios;
  @Autowired UsuarioAtualFixo usuarioAtual;
  @Autowired JdbcTemplate jdbc;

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

    lancador = usuarios.save(Usuario.novo("lanc-041@condominio.com", "Lançador", Perfil.LANCADOR));
    financeiro =
        usuarios.save(Usuario.novo("fin-041@condominio.com", "Financeiro", Perfil.FINANCEIRO));
    sindico = usuarios.save(Usuario.novo("sind-041@condominio.com", "Síndico", Perfil.SINDICO));
    categoria =
        categorias.save(Categoria.nova("Categoria FIN041", GrupoCategoria.MANUTENCAO, false));
    fornecedor =
        fornecedores.save(
            Fornecedor.novo(
                new FornecedorDados(
                    "Fornecedor FIN041 LTDA",
                    "97458533000153",
                    TipoFornecedor.PJ,
                    categoria.getId(),
                    null,
                    SituacaoFornecedor.ATIVO),
                categoria,
                SituacaoFornecedor.ATIVO));
  }

  @Test
  void filaMostraApenasOQueCadaPerfilPodeAprovarComFiltrosEContador() throws Exception {
    // Despesa 1: R$ 1.200 (1 aprovação, sem alerta)
    Despesa pequena =
        lancar("NF-041-1", new BigDecimal("1200.00"), "Manutenção preventiva 10/2026");
    // Despesa 2: R$ 4.500 (2 aprovações, com alerta A05: texto cita 01/2026 em competência 10/2026)
    Despesa grandeAlerta =
        lancar("NF-041-2", new BigDecimal("4500.00"), "Manutenção referente a 01/2026 elevador");

    // LANCADOR e REVISOR não acessam a fila.
    usuarioAtual.definir(lancador);
    mvc.perform(get("/a-aprovar")).andExpect(status().isForbidden());
    usuarioAtual.definir(Usuario.novo("rev-041@condominio.com", "Revisor", Perfil.REVISOR));
    mvc.perform(get("/a-aprovar")).andExpect(status().isForbidden());

    // SÍNDICO antes da 1ª aprovação do FINANCEIRO vê apenas a pequena (que ele pode aprovar
    // direto),
    // NÃO vê a grande de 2 aprovações.
    usuarioAtual.definir(sindico);
    var filaSindicoAntes = mvc.perform(get("/a-aprovar")).andExpect(status().isOk()).andReturn();
    assertThat(filaSindicoAntes.getResponse().getContentAsString())
        .contains(pequena.getCodigo())
        .doesNotContain(grandeAlerta.getCodigo());

    // FINANCEIRO vê ambas e filtra por "alerta" e "limite" via HTMX.
    usuarioAtual.definir(financeiro);
    var filaFinTodas = mvc.perform(get("/a-aprovar")).andExpect(status().isOk()).andReturn();
    assertThat(filaFinTodas.getResponse().getContentAsString())
        .contains(pequena.getCodigo())
        .contains(grandeAlerta.getCodigo())
        .contains("0 de 2")
        // FIN-093: tabela com valor líquido e link para a ficha, onde se aprova ou recusa.
        .contains("Valor líquido")
        .contains("/despesas/" + grandeAlerta.getId())
        .contains("bg-alerta-fundo")
        .doesNotContain("/a-aprovar/" + grandeAlerta.getId() + "/aprovar");

    var filaFinAlerta =
        mvc.perform(get("/a-aprovar").param("filtro", "alerta").header("HX-Request", "true"))
            .andExpect(status().isOk())
            .andReturn();
    assertThat(filaFinAlerta.getResponse().getContentAsString())
        .contains(grandeAlerta.getCodigo())
        .doesNotContain(pequena.getCodigo())
        .doesNotContain("<html");

    var filaFinLimite =
        mvc.perform(get("/a-aprovar").param("filtro", "limite"))
            .andExpect(status().isOk())
            .andReturn();
    assertThat(filaFinLimite.getResponse().getContentAsString())
        .contains(grandeAlerta.getCodigo())
        .doesNotContain(pequena.getCodigo());

    // FINANCEIRO dá a 1ª aprovação na grande pela fila -> some da fila do FINANCEIRO e aparece na
    // do SÍNDICO com "1 de 2".
    mvc.perform(post("/a-aprovar/{id}/aprovar", grandeAlerta.getId()))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/a-aprovar?filtro=todas"));

    var filaFinDepois = mvc.perform(get("/a-aprovar")).andExpect(status().isOk()).andReturn();
    assertThat(filaFinDepois.getResponse().getContentAsString())
        .doesNotContain(grandeAlerta.getCodigo());

    usuarioAtual.definir(sindico);
    var filaSindicoDepois = mvc.perform(get("/a-aprovar")).andExpect(status().isOk()).andReturn();
    assertThat(filaSindicoDepois.getResponse().getContentAsString())
        .contains(grandeAlerta.getCodigo())
        .contains("1 de 2");

    // SÍNDICO dá a 2ª aprovação -> status vira APROVADA e some da fila.
    mvc.perform(post("/a-aprovar/{id}/aprovar", grandeAlerta.getId()))
        .andExpect(status().is3xxRedirection());
    assertThat(despesaService.buscar(grandeAlerta.getId()).getStatus())
        .isEqualTo(StatusDespesa.APROVADA);
  }

  private Despesa lancar(String nf, BigDecimal valor, String descricao) {
    usuarioAtual.definir(lancador);
    return despesaService.lancar(
        new DespesaDados(
            fornecedor.getId(),
            categoria.getId(),
            null,
            descricao,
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
