package br.com.condominio.financeiro.despesa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.condominio.financeiro.RelogioFixoTestConfig;
import br.com.condominio.financeiro.alerta.Alerta;
import br.com.condominio.financeiro.alerta.AlertaService;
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
import br.com.condominio.financeiro.extrato.ConciliacaoService;
import br.com.condominio.financeiro.extrato.ImportacaoExtratoService;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixo;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixoConfig;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Teste da FIN-060: ficha da despesa exibe linha do tempo única com alterações (Envers com campo,
 * antes e depois), aprovações, alertas e respostas, e conciliação bancária.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({RelogioFixoTestConfig.class, UsuarioAtualFixoConfig.class})
@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class HistoricoFichaDespesaIntegracaoTest {

  @Container @ServiceConnection
  static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer(DockerImageName.parse("postgres:16.16"));

  private static final byte[] PDF = "%PDF-1.4\n% fin060\n".getBytes(StandardCharsets.US_ASCII);

  @Autowired MockMvc mvc;
  @Autowired DespesaService despesaService;
  @Autowired AprovacaoService aprovacaoService;
  @Autowired AlertaService alertaService;
  @Autowired ImportacaoExtratoService importacaoService;
  @Autowired ConciliacaoService conciliacaoService;
  @Autowired AuditoriaDespesaService auditoriaService;
  @Autowired AlcadaRepository alcadas;
  @Autowired ContaRepository contas;
  @Autowired FornecedorRepository fornecedores;
  @Autowired CategoriaRepository categorias;
  @Autowired UsuarioRepository usuarios;
  @Autowired UsuarioAtualFixo usuarioAtual;

  @Test
  void exibeLinhaDoTempoUnicaComEnversAntesDepoisAprovacaoAlertaRespostaEConciliacao()
      throws Exception {
    alcadas.save(
        Alcada.nova(
            new BigDecimal("2000.00"),
            new BigDecimal("20000.00"),
            LocalDate.of(2025, 1, 1),
            null,
            null));
    Usuario lancador =
        usuarios.save(Usuario.novo("lanc-060@condominio.com", "Ana Lançadora", Perfil.LANCADOR));
    Usuario financeiro =
        usuarios.save(
            Usuario.novo("fin-060@condominio.com", "Carlos Financeiro", Perfil.FINANCEIRO));
    Conta conta =
        contas.save(
            Conta.nova(
                new ContaDados(
                    "Sicoob FIN060",
                    "Sicoob",
                    "4340",
                    "60001-1",
                    TipoConta.CORRENTE,
                    new BigDecimal("10000.00"),
                    LocalDate.of(2025, 1, 1))));
    Categoria categoria =
        categorias.save(Categoria.nova("Jardinagem FIN060", GrupoCategoria.ORDINARIA, false));
    Fornecedor fornecedor =
        fornecedores.save(
            Fornecedor.novo(
                new FornecedorDados(
                    "Jotas FIN060 LTDA",
                    "97458533000153",
                    TipoFornecedor.PJ,
                    categoria.getId(),
                    null,
                    SituacaoFornecedor.ATIVO),
                categoria,
                SituacaoFornecedor.ATIVO));

    // 1) Cria despesa (commit grava revisão ADD no Envers).
    usuarioAtual.definir(lancador);
    Despesa d =
        despesaService.lancar(
            new DespesaDados(
                fornecedor.getId(),
                categoria.getId(),
                null,
                "Poda inicial",
                LocalDate.of(2026, 10, 1),
                "NF-60",
                LocalDate.of(2026, 10, 2),
                1,
                1,
                LocalDate.of(2026, 10, 15),
                null,
                FormaPagamento.BOLETO,
                null,
                OrigemRecurso.PREVISAO_ORCAMENTARIA,
                new BigDecimal("500.00"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                TipoGasto.EVENTUAL,
                null,
                List.of(
                    new AnexoComprovante(
                        TipoComprovante.NF, new ArquivoEnviado("nf.pdf", PDF), null))));

    // 2) Edita descrição e valor (commit grava revisão MOD no Envers).
    despesaService.alterar(
        d.getId(),
        new DespesaDados(
            fornecedor.getId(),
            categoria.getId(),
            null,
            "Poda completa das árvores",
            LocalDate.of(2026, 10, 1),
            "NF-60",
            LocalDate.of(2026, 10, 2),
            1,
            1,
            LocalDate.of(2026, 10, 15),
            null,
            FormaPagamento.BOLETO,
            null,
            OrigemRecurso.PREVISAO_ORCAMENTARIA,
            new BigDecimal("650.00"),
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            TipoGasto.EVENTUAL,
            null,
            List.of()));

    // 3) Alerta + resposta.
    Alerta alerta =
        alertaService.registrarSeNovo(d, "A05", "Divergência de competência").orElseThrow();
    usuarioAtual.definir(financeiro);
    alertaService.responder(alerta.getId(), "Confirmado com o síndico.");

    // 4) Aprovação.
    aprovacaoService.aprovar(d.getId());

    // 5) Pagamento + conciliação bancária.
    usuarioAtual.definir(lancador);
    despesaService.marcarComoPaga(d.getId(), LocalDate.of(2026, 10, 15), conta.getId(), null);

    usuarioAtual.definir(financeiro);
    String ofx =
        """
        OFXHEADER:100
        DATA:OFXSGML
        CHARSET:1252
        <OFX>
        <BANKMSGSRSV1><STMTTRNRS><STMTRS>
        <BANKACCTFROM><ACCTID>60001-1</ACCTID></BANKACCTFROM>
        <BANKTRANLIST>
        <STMTTRN><DTPOSTED>20261015100000[-3:BRT]<TRNAMT>-650.00<FITID>FIT-60-1<MEMO>BOLETO JOTAS</STMTTRN>
        </BANKTRANLIST>
        </STMTRS></STMTTRNRS></BANKMSGSRSV1>
        </OFX>
        """;
    importacaoService.importar("out-60.ofx", ofx.getBytes(StandardCharsets.ISO_8859_1), null);
    conciliacaoService.conciliarAutomaticamente(conta.getId());

    // Linha do tempo contém Envers (campo/antes/depois), Alerta, Resposta, Aprovação e Conciliação.
    List<EventoHistoricoDespesa> timeline = auditoriaService.linhaDoTempo(d.getId());
    assertThat(timeline)
        .anySatisfy(ev -> {
          assertThat(ev.tipo()).isEqualTo("Alterado");
          assertThat(ev.autor()).isEqualTo("lanc-060@condominio.com");
          assertThat(ev.mudancas())
              .contains(new MudancaCampo("Descrição", "Poda inicial", "Poda completa das árvores"));
        })
        .anySatisfy(ev -> assertThat(ev.tipo()).isEqualTo("Alerta A05"))
        .anySatisfy(ev -> {
          assertThat(ev.tipo()).isEqualTo("Resposta de alerta");
          assertThat(ev.autor()).isEqualTo("Carlos Financeiro");
        })
        .anySatisfy(ev -> assertThat(ev.tipo()).isEqualTo("Aprovada"))
        .anySatisfy(ev -> {
          assertThat(ev.tipo()).isEqualTo("Conciliação");
          assertThat(ev.mudancas()).anyMatch(m -> m.depois().contains("BOLETO JOTAS"));
        });

    // Renderização na ficha /despesas/{id}.
    mvc.perform(get("/despesas/" + d.getId()))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("Histórico de alterações")))
        .andExpect(content().string(containsString("Poda inicial")))
        .andExpect(content().string(containsString("Poda completa das árvores")))
        .andExpect(content().string(containsString("Confirmado com o síndico.")))
        .andExpect(content().string(containsString("BOLETO JOTAS")));
  }
}
