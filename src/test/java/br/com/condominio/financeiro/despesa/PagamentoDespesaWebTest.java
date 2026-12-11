package br.com.condominio.financeiro.despesa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.aprovacao.AprovacaoService;
import br.com.condominio.financeiro.armazenamento.ArquivoEnviado;
import br.com.condominio.financeiro.cadastro.alcada.Alcada;
import br.com.condominio.financeiro.cadastro.alcada.AlcadaRepository;
import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.categoria.CategoriaRepository;
import br.com.condominio.financeiro.cadastro.categoria.GrupoCategoria;
import br.com.condominio.financeiro.cadastro.conta.Conta;
import br.com.condominio.financeiro.cadastro.conta.ContaDados;
import br.com.condominio.financeiro.cadastro.conta.ContaRepository;
import br.com.condominio.financeiro.cadastro.conta.TipoConta;
import br.com.condominio.financeiro.cadastro.fornecedor.Fornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorDados;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorRepository;
import br.com.condominio.financeiro.cadastro.fornecedor.SituacaoFornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.TipoFornecedor;
import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.despesa.regras.ValidacaoDespesaException;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Testes da FIN-043: tela "A pagar" ordenada por vencimento, marcação como PAGA com data, conta e
 * comprovante opcional, e garantia de respeito à regra B10.
 */
@AutoConfigureMockMvc
@Import(UsuarioAtualFixoConfig.class)
@Transactional
class PagamentoDespesaWebTest extends IntegracaoTest {

  private static final byte[] PDF = "%PDF-1.4\n% fin043\n".getBytes(StandardCharsets.US_ASCII);

  @Autowired MockMvc mvc;
  @Autowired DespesaService servico;
  @Autowired AprovacaoService aprovacaoService;
  @Autowired AlcadaRepository alcadas;
  @Autowired ContaRepository contas;
  @Autowired FornecedorRepository fornecedores;
  @Autowired CategoriaRepository categorias;
  @Autowired UsuarioRepository usuarios;
  @Autowired UsuarioAtualFixo usuarioAtual;
  @Autowired JdbcTemplate jdbc;

  private Usuario lancador;
  private Usuario financeiro;
  private Categoria categoria;
  private Fornecedor fornecedor;
  private Conta conta;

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
    lancador = usuarios.save(Usuario.novo("lanc-043@condominio.com", "Lançador", Perfil.LANCADOR));
    financeiro =
        usuarios.save(Usuario.novo("fin-043@condominio.com", "Financeiro", Perfil.FINANCEIRO));
    categoria =
        categorias.save(Categoria.nova("Categoria FIN043", GrupoCategoria.MANUTENCAO, false));
    fornecedor =
        fornecedores.save(
            Fornecedor.novo(
                new FornecedorDados(
                    "Fornecedor FIN043 LTDA",
                    "97458533000153",
                    TipoFornecedor.PJ,
                    categoria.getId(),
                    null,
                    SituacaoFornecedor.ATIVO),
                categoria,
                SituacaoFornecedor.ATIVO));
    conta =
        contas.save(
            Conta.nova(
                new ContaDados(
                    "Sicoob FIN043",
                    "Sicoob",
                    "4340",
                    "12345-6",
                    TipoConta.CORRENTE,
                    new BigDecimal("10000.00"),
                    LocalDate.of(2025, 1, 1))));
  }

  @Test
  void telaAPagarOrdenaPorVencimentoMarcaComoPagaERespeitaRegraB10() throws Exception {
    Despesa venceDepois = lancar("NF-043-2", LocalDate.of(2026, 10, 25));
    Despesa venceAntes = lancar("NF-043-1", LocalDate.of(2026, 10, 12));
    Despesa naoAprovada = lancar("NF-043-3", LocalDate.of(2026, 10, 10));

    // Aprova apenas as duas primeiras.
    usuarioAtual.definir(financeiro);
    aprovacaoService.aprovar(venceDepois.getId());
    aprovacaoService.aprovar(venceAntes.getId());

    // FINANCEIRO não acessa /a-pagar.
    mvc.perform(get("/a-pagar")).andExpect(status().isForbidden());

    // LANCADOR vê só as aprovadas, ordenadas por vencimento (venceAntes antes de venceDepois).
    usuarioAtual.definir(lancador);
    var lista = mvc.perform(get("/a-pagar")).andExpect(status().isOk()).andReturn();
    String html = lista.getResponse().getContentAsString();
    assertThat(html)
        .contains(venceAntes.getCodigo())
        .contains(venceDepois.getCodigo())
        .doesNotContain(naoAprovada.getCodigo());
    assertThat(html.indexOf(venceAntes.getCodigo()))
        .isLessThan(html.indexOf(venceDepois.getCodigo()));

    // Sem conta informada devolve erro e mantém APROVADA.
    mvc.perform(
            multipart("/a-pagar/{id}/pagar", venceAntes.getId())
                .param("dataPagamento", "2026-10-12"))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/a-pagar"))
        .andExpect(flash().attributeExists("erro"));
    assertThat(servico.buscar(venceAntes.getId()).getStatus()).isEqualTo(StatusDespesa.APROVADA);

    // Marca como paga com data, conta e comprovante de pagamento em PDF.
    MockMultipartFile recibo =
        new MockMultipartFile("comprovante", "recibo-pix.pdf", "application/pdf", PDF);
    mvc.perform(
            multipart("/a-pagar/{id}/pagar", venceAntes.getId())
                .file(recibo)
                .param("dataPagamento", "2026-10-12")
                .param("contaId", conta.getId().toString()))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/a-pagar"))
        .andExpect(flash().attributeExists("mensagem"));

    Despesa paga = servico.buscar(venceAntes.getId());
    assertThat(paga.getStatus()).isEqualTo(StatusDespesa.PAGA);
    assertThat(paga.getDataPagamento()).isEqualTo(LocalDate.of(2026, 10, 12));

    // FIN-094: ficha da despesa paga mostra a situação, a data, a conta e o recibo anexado.
    var fichaPaga =
        mvc.perform(get("/despesas/{id}", paga.getId())).andExpect(status().isOk()).andReturn();
    assertThat(fichaPaga.getResponse().getContentAsString())
        .contains(">Paga<")
        .contains("12/10/2026")
        .contains("Sicoob FIN043")
        .contains("recibo-pix.pdf")
        .doesNotContain("Aguardando 1 de")
        .doesNotContain("Aprovar despesa");
    assertThat(paga.getConta().getId()).isEqualTo(conta.getId());
    assertThat(servico.listarComprovantes(paga.getId()))
        .anyMatch(c -> c.getTipo() == TipoComprovante.COMPROVANTE_PAGAMENTO);

    // Regra B10: depois de PAGA, tentar alterar valor líquido continua bloqueado.
    assertThatThrownBy(() ->
            servico.alterar(
                paga.getId(),
                new DespesaDados(
                    fornecedor.getId(),
                    categoria.getId(),
                    null,
                    paga.getDescricao(),
                    paga.getCompetencia(),
                    paga.getNfNumero(),
                    paga.getNfData(),
                    paga.getParcela(),
                    paga.getTotalParcelas(),
                    paga.getVencimento(),
                    LocalDate.of(2026, 10, 13),
                    paga.getFormaPagamento(),
                    conta.getId(),
                    paga.getOrigemRecurso(),
                    new BigDecimal("999.99"),
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    paga.getTipoGasto(),
                    null,
                    List.of())))
        .isInstanceOf(ValidacaoDespesaException.class);

    // Tentar marcar como paga uma despesa ainda LANCADA é recusado.
    assertThatThrownBy(() ->
            servico.marcarComoPaga(
                naoAprovada.getId(), LocalDate.of(2026, 10, 12), conta.getId(), null))
        .isInstanceOf(CampoInvalidoException.class)
        .hasMessageContaining("aprovada");
  }

  private Despesa lancar(String nf, LocalDate vencimento) {
    usuarioAtual.definir(lancador);
    return servico.lancar(
        new DespesaDados(
            fornecedor.getId(),
            categoria.getId(),
            null,
            "Serviço a pagar " + nf,
            LocalDate.of(2026, 10, 1),
            nf,
            LocalDate.of(2026, 10, 2),
            1,
            1,
            vencimento,
            null,
            FormaPagamento.PIX,
            null,
            OrigemRecurso.PREVISAO_ORCAMENTARIA,
            new BigDecimal("850.00"),
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            TipoGasto.EVENTUAL,
            null,
            List.of(
                new AnexoComprovante(
                    TipoComprovante.NF, new ArquivoEnviado("nf.pdf", PDF), null))));
  }
}
