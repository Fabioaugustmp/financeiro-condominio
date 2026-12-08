package br.com.condominio.financeiro.extrato;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import br.com.condominio.financeiro.comum.AcessoNegadoException;
import br.com.condominio.financeiro.despesa.AnexoComprovante;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaDados;
import br.com.condominio.financeiro.despesa.DespesaRepository;
import br.com.condominio.financeiro.despesa.DespesaService;
import br.com.condominio.financeiro.despesa.FormaPagamento;
import br.com.condominio.financeiro.despesa.OrigemRecurso;
import br.com.condominio.financeiro.despesa.StatusDespesa;
import br.com.condominio.financeiro.despesa.TipoComprovante;
import br.com.condominio.financeiro.despesa.TipoGasto;
import br.com.condominio.financeiro.entrada.Entrada;
import br.com.condominio.financeiro.entrada.EntradaDados;
import br.com.condominio.financeiro.entrada.EntradaService;
import br.com.condominio.financeiro.entrada.FormaRecebimento;
import br.com.condominio.financeiro.entrada.OrigemEntrada;
import br.com.condominio.financeiro.entrada.StatusEntrada;
import br.com.condominio.financeiro.entrada.TransferenciaDados;
import br.com.condominio.financeiro.entrada.TransferenciaInterna;
import br.com.condominio.financeiro.entrada.TransferenciaInternaService;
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
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * Testes da FIN-051: conciliação automática cobrindo os três resultados ({@code CONCILIADO}, {@code
 * AMBIGUO} e {@code SEM_CORRESPONDENTE}), incluindo o caso real ambíguo das duas contas da
 * Equatorial de R$ 126,35 em 16/10/2026 (D0525 e D0526).
 */
@Import(UsuarioAtualFixoConfig.class)
@Transactional
class ConciliacaoAutomaticaTest extends IntegracaoTest {

  private static final byte[] PDF = "%PDF-1.4\n% fin051\n".getBytes(StandardCharsets.US_ASCII);

  @Autowired ImportacaoExtratoService importacaoService;
  @Autowired ConciliacaoService conciliacaoService;
  @Autowired LancamentoExtratoRepository lancamentos;
  @Autowired DespesaService despesaService;
  @Autowired DespesaRepository despesas;
  @Autowired AprovacaoService aprovacaoService;
  @Autowired EntradaService entradaService;
  @Autowired TransferenciaInternaService transferenciaService;
  @Autowired AlcadaRepository alcadas;
  @Autowired ContaRepository contas;
  @Autowired FornecedorRepository fornecedores;
  @Autowired CategoriaRepository categorias;
  @Autowired UsuarioRepository usuarios;
  @Autowired UsuarioAtualFixo usuarioAtual;
  @Autowired JdbcTemplate jdbc;

  private Usuario lancador;
  private Usuario financeiro;
  private Conta contaSicoob;
  private Conta contaMercadoPago;
  private Categoria categoriaEnergia;
  private Fornecedor equatorial;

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

    lancador = usuarios.save(Usuario.novo("lanc-051@condominio.com", "Lançador", Perfil.LANCADOR));
    financeiro =
        usuarios.save(Usuario.novo("fin-051@condominio.com", "Financeiro", Perfil.FINANCEIRO));
    contaSicoob =
        contas.save(
            Conta.nova(
                new ContaDados(
                    "Sicoob FIN051",
                    "Sicoob",
                    "4340",
                    "77889-1",
                    TipoConta.CORRENTE,
                    new BigDecimal("15000.00"),
                    LocalDate.of(2025, 1, 1))));
    contaMercadoPago =
        contas.save(
            Conta.nova(
                new ContaDados(
                    "Mercado Pago FIN051",
                    "Mercado Pago",
                    null,
                    "mp-051",
                    TipoConta.CARTEIRA_DIGITAL,
                    BigDecimal.ZERO,
                    LocalDate.of(2025, 1, 1))));
    categoriaEnergia =
        categorias.save(Categoria.nova("Energia FIN051", GrupoCategoria.ORDINARIA, false));
    equatorial =
        fornecedores.save(
            Fornecedor.novo(
                new FornecedorDados(
                    "Equatorial Energia FIN051",
                    "97458533000153",
                    TipoFornecedor.PJ,
                    categoriaEnergia.getId(),
                    null,
                    SituacaoFornecedor.ATIVO),
                categoriaEnergia,
                SituacaoFornecedor.ATIVO));
  }

  @Test
  void conciliaDespesaEntradaTransferenciaDetectaAmbiguidadeRealD0525D0526ESemCorrespondente() {
    // 1) Despesa PAGA de R$ 1.250,00 paga em 14/10/2026 (no extrato aparece em 15/10/2026 -> 1
    // dia).
    Despesa despesaPaga =
        criarDespesaPaga("NF-051-1", new BigDecimal("1250.00"), LocalDate.of(2026, 10, 14));

    // 2) Caso real ambíguo (FIN-051): duas contas da Equatorial de R$ 126,35 em 16/10/2026 (D0525 e
    // D0526).
    Despesa d0525 =
        criarDespesaPaga("NF-D0525", new BigDecimal("126.35"), LocalDate.of(2026, 10, 16));
    Despesa d0526 =
        criarDespesaPaga("NF-D0526", new BigDecimal("126.35"), LocalDate.of(2026, 10, 16));

    // 3) Transferência interna Sicoob -> Mercado Pago de R$ 300,00 em 18/10/2026.
    usuarioAtual.definir(lancador);
    TransferenciaInterna transf =
        transferenciaService.registrar(
            new TransferenciaDados(
                LocalDate.of(2026, 10, 18),
                LocalDate.of(2026, 10, 1),
                contaSicoob.getId(),
                contaMercadoPago.getId(),
                new BigDecimal("300.00"),
                BigDecimal.ZERO,
                "Recarga Mercado Pago",
                null));

    // 4) Entrada lançada de R$ 5.000,00 em 10/10/2026.
    Entrada entrada =
        entradaService.lancar(
            new EntradaDados(
                LocalDate.of(2026, 10, 10),
                contaSicoob.getId(),
                "Assiscon",
                FormaRecebimento.PIX,
                OrigemEntrada.GARANTIDORA_REPASSE,
                "Repasse outubro",
                new BigDecimal("5000.00"),
                LocalDate.of(2026, 10, 1),
                null));

    // LANCADOR não pode conciliar.
    assertThatThrownBy(() -> conciliacaoService.conciliarAutomaticamente(contaSicoob.getId()))
        .isInstanceOf(AcessoNegadoException.class);

    // Importa OFX com 5 lançamentos: 3 casam (despesa, transferência, entrada), 1 ambíguo (R$
    // 126,35), 1 sem correspondente.
    usuarioAtual.definir(financeiro);
    String ofx =
        """
        OFXHEADER:100
        DATA:OFXSGML
        CHARSET:1252
        <OFX>
        <BANKMSGSRSV1><STMTTRNRS><STMTRS>
        <BANKACCTFROM><ACCTID>77889-1</BANKACCTFROM>
        <BANKTRANLIST>
        <STMTTRN><DTPOSTED>20261015100000[-3:BRT]<TRNAMT>-1250.00<FITID>FIT-DESP<MEMO>PIX FORNECEDOR</STMTTRN>
        <STMTTRN><DTPOSTED>20261016100000[-3:BRT]<TRNAMT>-126.35<FITID>FIT-EQ-AMB<MEMO>EQUATORIAL ENERGIA</STMTTRN>
        <STMTTRN><DTPOSTED>20261018100000[-3:BRT]<TRNAMT>-300.00<FITID>FIT-TRANSF<MEMO>PIX MERCADO PAGO</STMTTRN>
        <STMTTRN><DTPOSTED>20261011100000[-3:BRT]<TRNAMT>5000.00<FITID>FIT-ENT<MEMO>CREDITO ASSISCON</STMTTRN>
        <STMTTRN><DTPOSTED>20261020100000[-3:BRT]<TRNAMT>-99.90<FITID>FIT-ORFAO<MEMO>SAIDA SEM LANCAMENTO</STMTTRN>
        </BANKTRANLIST>
        <LEDGERBAL><BALAMT>18223.75<DTASOF>20261031</LEDGERBAL>
        </STMTRS></STMTTRNRS></BANKMSGSRSV1>
        </OFX>
        """;
    importacaoService.importar("outubro-051.ofx", ofx.getBytes(StandardCharsets.ISO_8859_1), null);

    ResumoConciliacao resumo = conciliacaoService.conciliarAutomaticamente(contaSicoob.getId());
    assertThat(resumo.conciliados()).isEqualTo(3);
    assertThat(resumo.ambiguos()).isEqualTo(1);
    assertThat(resumo.semCorrespondente()).isEqualTo(1);

    // Despesa conciliada passou de PAGA para CONCILIADA; as duas ambíguas continuam PAGA.
    assertThat(despesas.findById(despesaPaga.getId()).orElseThrow().getStatus())
        .isEqualTo(StatusDespesa.CONCILIADA);
    assertThat(despesas.findById(d0525.getId()).orElseThrow().getStatus())
        .isEqualTo(StatusDespesa.PAGA);
    assertThat(despesas.findById(d0526.getId()).orElseThrow().getStatus())
        .isEqualTo(StatusDespesa.PAGA);

    // Entrada e transferência marcadas como CONCILIADA.
    assertThat(entradaService.buscar(entrada.getId()).getStatus())
        .isEqualTo(StatusEntrada.CONCILIADA);
    assertThat(transferenciaService.buscar(transf.getId()).getStatus())
        .isEqualTo(StatusEntrada.CONCILIADA);

    // Lançamento ambíguo aponta exatamente as 2 candidatas D0525 e D0526.
    LancamentoExtrato ambiguo =
        lancamentos.findDetalhados(contaSicoob.getId()).stream()
            .filter(l -> "FIT-EQ-AMB".equals(l.getFitid()))
            .findFirst()
            .orElseThrow();
    assertThat(ambiguo.getStatusConciliacao()).isEqualTo(StatusConciliacao.AMBIGUO);
    assertThat(conciliacaoService.candidatasDespesa(ambiguo))
        .extracting(Despesa::getId)
        .containsExactlyInAnyOrder(d0525.getId(), d0526.getId());
    assertThat(conciliacaoService.candidatasEntrada(ambiguo)).isEmpty();

    // Também concilia a ponta de entrada da transferência no Mercado Pago e detecta entrada sem
    // correspondente.
    String ofxMp =
        """
        OFXHEADER:100
        DATA:OFXSGML
        CHARSET:1252
        <OFX>
        <BANKMSGSRSV1><STMTTRNRS><STMTRS>
        <BANKACCTFROM><ACCTID>mp-051</BANKACCTFROM>
        <BANKTRANLIST>
        <STMTTRN><DTPOSTED>20261018100000[-3:BRT]<TRNAMT>300.00<FITID>FIT-MP-IN<MEMO>TED RECEBIDA SICOOB</STMTTRN>
        <STMTTRN><DTPOSTED>20261019100000[-3:BRT]<TRNAMT>45.00<FITID>FIT-MP-SEM<MEMO>CREDITO DESCONHECIDO</STMTTRN>
        </BANKTRANLIST>
        <LEDGERBAL><BALAMT>345.00<DTASOF>20261031</LEDGERBAL>
        </STMTRS></STMTTRNRS></BANKMSGSRSV1>
        </OFX>
        """;
    importacaoService.importar("mp-051.ofx", ofxMp.getBytes(StandardCharsets.ISO_8859_1), null);
    ResumoConciliacao resumoMp =
        conciliacaoService.conciliarAutomaticamente(contaMercadoPago.getId());
    assertThat(resumoMp.conciliados()).isEqualTo(1);
    assertThat(resumoMp.semCorrespondente()).isEqualTo(1);
    assertThat(conciliacaoService.candidatasEntrada(resumoMp.semCorrespondenteLista().get(0)))
        .isEmpty();
  }

  private Despesa criarDespesaPaga(String nf, BigDecimal valor, LocalDate dataPagamento) {
    usuarioAtual.definir(lancador);
    Despesa d =
        despesaService.lancar(
            new DespesaDados(
                equatorial.getId(),
                categoriaEnergia.getId(),
                null,
                "Fatura energia " + nf,
                LocalDate.of(2026, 10, 1),
                nf,
                LocalDate.of(2026, 10, 2),
                1,
                1,
                dataPagamento,
                null,
                FormaPagamento.DEBITO_AUTOMATICO,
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
    return despesaService.marcarComoPaga(d.getId(), dataPagamento, contaSicoob.getId(), null);
  }
}
