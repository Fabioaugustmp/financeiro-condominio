package br.com.condominio.financeiro.fechamento;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.alerta.Alerta;
import br.com.condominio.financeiro.alerta.AlertaRepository;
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
import br.com.condominio.financeiro.despesa.AnexoComprovante;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaDados;
import br.com.condominio.financeiro.despesa.DespesaService;
import br.com.condominio.financeiro.despesa.FormaPagamento;
import br.com.condominio.financeiro.despesa.OrigemRecurso;
import br.com.condominio.financeiro.despesa.TipoComprovante;
import br.com.condominio.financeiro.despesa.TipoGasto;
import br.com.condominio.financeiro.entrada.EntradaDados;
import br.com.condominio.financeiro.entrada.EntradaService;
import br.com.condominio.financeiro.entrada.FormaRecebimento;
import br.com.condominio.financeiro.entrada.OrigemEntrada;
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
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * Testes da FIN-055: avalia todas as pré-condições de fechamento verdes e cada uma das quatro
 * pré-condições falhando isoladamente.
 */
@Import(UsuarioAtualFixoConfig.class)
@Transactional
class ChecklistFechamentoServiceTest extends IntegracaoTest {

  private static final byte[] PDF = "%PDF-1.4\n% fin055\n".getBytes(StandardCharsets.US_ASCII);
  private static final YearMonth OUTUBRO_2026 = YearMonth.of(2026, 10);

  @Autowired ChecklistFechamentoService checklistService;
  @Autowired ImportacaoExtratoService importacaoService;
  @Autowired ConciliacaoService conciliacaoService;
  @Autowired DespesaService despesaService;
  @Autowired AprovacaoService aprovacaoService;
  @Autowired EntradaService entradaService;
  @Autowired AlertaService alertaService;
  @Autowired AlertaRepository alertas;
  @Autowired AlcadaRepository alcadas;
  @Autowired ContaRepository contas;
  @Autowired FornecedorRepository fornecedores;
  @Autowired CategoriaRepository categorias;
  @Autowired UsuarioRepository usuarios;
  @Autowired UsuarioAtualFixo usuarioAtual;
  @Autowired JdbcTemplate jdbc;

  private Usuario lancador;
  private Usuario financeiro;
  private Conta contaUnica;
  private Categoria categoria;
  private Fornecedor fornecedor;

  @BeforeEach
  void prepararBaseLimpa() {
    jdbc.execute("DELETE FROM alerta");
    jdbc.execute("DELETE FROM lancamento_extrato");
    jdbc.execute("DELETE FROM importacao_extrato");
    jdbc.execute("DELETE FROM comprovante");
    jdbc.execute("DELETE FROM transferencia_interna");
    jdbc.execute("DELETE FROM entrada");
    jdbc.execute("DELETE FROM despesa");
    jdbc.execute("DELETE FROM conta");
    jdbc.execute("DELETE FROM alcada");

    alcadas.save(
        Alcada.nova(
            new BigDecimal("2000.00"),
            new BigDecimal("20000.00"),
            LocalDate.of(2025, 1, 1),
            null,
            null));
    lancador = usuarios.save(Usuario.novo("lanc-055@condominio.com", "Lançador", Perfil.LANCADOR));
    financeiro =
        usuarios.save(Usuario.novo("fin-055@condominio.com", "Financeiro", Perfil.FINANCEIRO));
    contaUnica =
        contas.save(
            Conta.nova(
                new ContaDados(
                    "Sicoob Principal",
                    "Sicoob",
                    "4340",
                    "55001-1",
                    TipoConta.CORRENTE,
                    new BigDecimal("10000.00"),
                    LocalDate.of(2025, 1, 1))));
    categoria = categorias.save(Categoria.nova("Energia FIN055", GrupoCategoria.ORDINARIA, false));
    fornecedor =
        fornecedores.save(
            Fornecedor.novo(
                new FornecedorDados(
                    "Equatorial FIN055",
                    "97458533000153",
                    TipoFornecedor.PJ,
                    categoria.getId(),
                    null,
                    SituacaoFornecedor.ATIVO),
                categoria,
                SituacaoFornecedor.ATIVO));
  }

  @Test
  void todasPreCondicoesVerdesQuandoMesEstaCompletoEConciliado() {
    Despesa d = criarDespesaPaga("NF-55-1", new BigDecimal("1000.00"), LocalDate.of(2026, 10, 10));
    criarEntrada(new BigDecimal("3000.00"), LocalDate.of(2026, 10, 5));
    // Saldo esperado: 10000 + 3000 - 1000 = 12000.00
    importarOfxConciliado("20261001", "20261031", "20261031", "12000.00", true);

    ChecklistFechamento checklist = checklistService.avaliar(OUTUBRO_2026);
    assertThat(checklist.prontoParaFechar()).isTrue();
    assertThat(checklist.item(ChecklistFechamentoService.COD_EXTRATO_COMPLETO).isOk()).isTrue();
    assertThat(checklist.item(ChecklistFechamentoService.COD_SEM_PENDENCIAS_EXTRATO).isOk())
        .isTrue();
    assertThat(checklist.item(ChecklistFechamentoService.COD_ALERTAS_RESPONDIDOS).isOk()).isTrue();
    assertThat(checklist.item(ChecklistFechamentoService.COD_SALDO_CONFERE).isOk()).isTrue();
    assertThat(checklist.saldos()).hasSize(1);
    assertThat(checklist.saldos().get(0).saldoCalculado()).isEqualByComparingTo("12000.00");
    assertThat(checklist.saldos().get(0).confere()).isTrue();
    assertThat(d.getId()).isNotNull();
  }

  @Test
  void falhaIsoladaExtratoIncompletoQuandoNaoCobreMesInteiro() {
    criarDespesaPaga("NF-55-2", new BigDecimal("1000.00"), LocalDate.of(2026, 10, 10));
    criarEntrada(new BigDecimal("3000.00"), LocalDate.of(2026, 10, 5));
    // Extrato só vai até 20/10/2026 (não cobre o mês inteiro).
    importarOfxConciliado("20261001", "20261020", "20261020", "12000.00", true);

    ChecklistFechamento checklist = checklistService.avaliar(OUTUBRO_2026);
    assertThat(checklist.prontoParaFechar()).isFalse();
    assertThat(checklist.item(ChecklistFechamentoService.COD_EXTRATO_COMPLETO).isOk()).isFalse();
    assertThat(checklist.item(ChecklistFechamentoService.COD_SEM_PENDENCIAS_EXTRATO).isOk())
        .isTrue();
    assertThat(checklist.item(ChecklistFechamentoService.COD_ALERTAS_RESPONDIDOS).isOk()).isTrue();
  }

  @Test
  void falhaIsoladaLancamentoExtratoPendente() {
    criarDespesaPaga("NF-55-3", new BigDecimal("1000.00"), LocalDate.of(2026, 10, 10));
    criarEntrada(new BigDecimal("3000.00"), LocalDate.of(2026, 10, 5));
    // Importa sem rodar conciliação -> lançamentos ficam PENDENTE.
    importarOfxConciliado("20261001", "20261031", "20261031", "12000.00", false);

    ChecklistFechamento checklist = checklistService.avaliar(OUTUBRO_2026);
    assertThat(checklist.prontoParaFechar()).isFalse();
    assertThat(checklist.item(ChecklistFechamentoService.COD_EXTRATO_COMPLETO).isOk()).isTrue();
    assertThat(checklist.item(ChecklistFechamentoService.COD_SEM_PENDENCIAS_EXTRATO).isOk())
        .isFalse();
    assertThat(checklist.item(ChecklistFechamentoService.COD_ALERTAS_RESPONDIDOS).isOk()).isTrue();
    assertThat(checklist.item(ChecklistFechamentoService.COD_SALDO_CONFERE).isOk()).isTrue();
  }

  @Test
  void falhaIsoladaAlertaSemRespostaNoMes() {
    Despesa d = criarDespesaPaga("NF-55-4", new BigDecimal("1000.00"), LocalDate.of(2026, 10, 10));
    criarEntrada(new BigDecimal("3000.00"), LocalDate.of(2026, 10, 5));
    importarOfxConciliado("20261001", "20261031", "20261031", "12000.00", true);
    alertaService.registrarSeNovo(d, "A05", "Alerta pendente de teste no mês");

    ChecklistFechamento checklist = checklistService.avaliar(OUTUBRO_2026);
    assertThat(checklist.prontoParaFechar()).isFalse();
    assertThat(checklist.item(ChecklistFechamentoService.COD_EXTRATO_COMPLETO).isOk()).isTrue();
    assertThat(checklist.item(ChecklistFechamentoService.COD_SEM_PENDENCIAS_EXTRATO).isOk())
        .isTrue();
    assertThat(checklist.item(ChecklistFechamentoService.COD_ALERTAS_RESPONDIDOS).isOk()).isFalse();
    assertThat(checklist.item(ChecklistFechamentoService.COD_SALDO_CONFERE).isOk()).isTrue();

    // Respondendo o alerta, volta a ficar verde.
    Alerta aberto = alertas.findDetalhadosPorDespesa(d.getId()).get(0);
    alertaService.responder(aberto.getId(), "Conferido e justificado.");
    assertThat(checklistService.avaliar(OUTUBRO_2026).prontoParaFechar()).isTrue();
  }

  @Test
  void falhaIsoladaSaldoCalculadoDiferenteDoExtrato() {
    criarDespesaPaga("NF-55-5", new BigDecimal("1000.00"), LocalDate.of(2026, 10, 10));
    criarEntrada(new BigDecimal("3000.00"), LocalDate.of(2026, 10, 5));
    // Saldo calculado é 12000.00, mas banco informa 11999.99 (tolerância zero!).
    importarOfxConciliado("20261001", "20261031", "20261031", "11999.99", true);

    ChecklistFechamento checklist = checklistService.avaliar(OUTUBRO_2026);
    assertThat(checklist.prontoParaFechar()).isFalse();
    assertThat(checklist.item(ChecklistFechamentoService.COD_EXTRATO_COMPLETO).isOk()).isTrue();
    assertThat(checklist.item(ChecklistFechamentoService.COD_SEM_PENDENCIAS_EXTRATO).isOk())
        .isTrue();
    assertThat(checklist.item(ChecklistFechamentoService.COD_ALERTAS_RESPONDIDOS).isOk()).isTrue();
    assertThat(checklist.item(ChecklistFechamentoService.COD_SALDO_CONFERE).isOk()).isFalse();
    assertThat(checklist.saldos().get(0).diferenca()).isEqualByComparingTo("0.01");
  }

  private void importarOfxConciliado(
      String dtStart, String dtEnd, String dtAsOf, String balAmt, boolean conciliar) {
    usuarioAtual.definir(financeiro);
    String ofx =
        """
        OFXHEADER:100
        DATA:OFXSGML
        CHARSET:1252
        <OFX>
        <BANKMSGSRSV1><STMTTRNRS><STMTRS>
        <BANKACCTFROM><ACCTID>55001-1</ACCTID></BANKACCTFROM>
        <BANKTRANLIST>
        <DTSTART>%s
        <DTEND>%s
        <STMTTRN><DTPOSTED>20261005100000[-3:BRT]<TRNAMT>3000.00<FITID>FIT-55-IN<MEMO>REPASSE</STMTTRN>
        <STMTTRN><DTPOSTED>20261010100000[-3:BRT]<TRNAMT>-1000.00<FITID>FIT-55-OUT<MEMO>EQUATORIAL</STMTTRN>
        </BANKTRANLIST>
        <LEDGERBAL><BALAMT>%s<DTASOF>%s</LEDGERBAL>
        </STMTRS></STMTTRNRS></BANKMSGSRSV1>
        </OFX>
        """
            .formatted(dtStart, dtEnd, balAmt, dtAsOf);
    importacaoService.importar("out-55.ofx", ofx.getBytes(StandardCharsets.ISO_8859_1), null);
    if (conciliar) {
      conciliacaoService.conciliarAutomaticamente(contaUnica.getId());
    }
  }

  private void criarEntrada(BigDecimal valor, LocalDate data) {
    usuarioAtual.definir(lancador);
    entradaService.lancar(
        new EntradaDados(
            data,
            contaUnica.getId(),
            "Assiscon",
            FormaRecebimento.PIX,
            OrigemEntrada.GARANTIDORA_REPASSE,
            "Repasse mensal",
            valor,
            data.withDayOfMonth(1),
            null));
  }

  private Despesa criarDespesaPaga(String nf, BigDecimal valor, LocalDate dataPagamento) {
    usuarioAtual.definir(lancador);
    Despesa d =
        despesaService.lancar(
            new DespesaDados(
                fornecedor.getId(),
                categoria.getId(),
                null,
                "Fatura " + nf,
                dataPagamento.withDayOfMonth(1),
                nf,
                LocalDate.of(2026, 10, 2),
                1,
                1,
                dataPagamento,
                null,
                FormaPagamento.BOLETO,
                null,
                OrigemRecurso.PREVISAO_ORCAMENTARIA,
                valor,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                TipoGasto.FIXO,
                null,
                List.of(
                    new AnexoComprovante(
                        TipoComprovante.NF, new ArquivoEnviado("nf.pdf", PDF), null))));
    usuarioAtual.definir(financeiro);
    aprovacaoService.aprovar(d.getId());
    usuarioAtual.definir(lancador);
    return despesaService.marcarComoPaga(d.getId(), dataPagamento, contaUnica.getId(), null);
  }
}
