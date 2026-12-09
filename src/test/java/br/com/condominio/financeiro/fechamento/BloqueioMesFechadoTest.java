package br.com.condominio.financeiro.fechamento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.armazenamento.ArquivoEnviado;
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
import br.com.condominio.financeiro.despesa.AnexoComprovante;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaDados;
import br.com.condominio.financeiro.despesa.DespesaService;
import br.com.condominio.financeiro.despesa.FormaPagamento;
import br.com.condominio.financeiro.despesa.OrigemRecurso;
import br.com.condominio.financeiro.despesa.TipoComprovante;
import br.com.condominio.financeiro.despesa.TipoGasto;
import br.com.condominio.financeiro.despesa.regras.ValidacaoDespesaException;
import br.com.condominio.financeiro.entrada.Entrada;
import br.com.condominio.financeiro.entrada.EntradaDados;
import br.com.condominio.financeiro.entrada.EntradaService;
import br.com.condominio.financeiro.entrada.FormaRecebimento;
import br.com.condominio.financeiro.entrada.OrigemEntrada;
import br.com.condominio.financeiro.entrada.TransferenciaDados;
import br.com.condominio.financeiro.entrada.TransferenciaInternaService;
import br.com.condominio.financeiro.extrato.ConciliacaoService;
import br.com.condominio.financeiro.extrato.ImportacaoExtratoService;
import br.com.condominio.financeiro.extrato.LancamentoExtrato;
import br.com.condominio.financeiro.extrato.LancamentoExtratoRepository;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixo;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixoConfig;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * Testes da FIN-057 (regra B09): nenhuma criação ou edição em despesa, entrada, transferência ou
 * conciliação de mês fechado é permitida.
 */
@Import(UsuarioAtualFixoConfig.class)
@Transactional
class BloqueioMesFechadoTest extends IntegracaoTest {

  private static final byte[] PDF = "%PDF-1.4\n% fin057\n".getBytes(StandardCharsets.US_ASCII);
  private static final LocalDate MES_FECHADO = LocalDate.of(2026, 9, 1);
  private static final LocalDate MES_ABERTO = LocalDate.of(2026, 10, 1);

  @Autowired FechamentoRepository fechamentos;
  @Autowired DespesaService despesaService;
  @Autowired EntradaService entradaService;
  @Autowired TransferenciaInternaService transferenciaService;
  @Autowired ImportacaoExtratoService importacaoService;
  @Autowired ConciliacaoService conciliacaoService;
  @Autowired LancamentoExtratoRepository lancamentos;
  @Autowired ContaRepository contas;
  @Autowired FornecedorRepository fornecedores;
  @Autowired CategoriaRepository categorias;
  @Autowired UsuarioRepository usuarios;
  @Autowired UsuarioAtualFixo usuarioAtual;
  @Autowired JdbcTemplate jdbc;

  private Usuario lancador;
  private Usuario financeiro;
  private Conta contaA;
  private Conta contaB;
  private Categoria categoria;
  private Fornecedor fornecedor;

  @BeforeEach
  void preparar() {
    jdbc.execute("DELETE FROM fechamento");
    lancador = usuarios.save(Usuario.novo("lanc-057@condominio.com", "Lançador", Perfil.LANCADOR));
    financeiro =
        usuarios.save(Usuario.novo("fin-057@condominio.com", "Financeiro", Perfil.FINANCEIRO));
    contaA =
        contas.save(
            Conta.nova(
                new ContaDados(
                    "Sicoob FIN057",
                    "Sicoob",
                    "4340",
                    "57001-1",
                    TipoConta.CORRENTE,
                    new BigDecimal("10000.00"),
                    LocalDate.of(2025, 1, 1))));
    contaB =
        contas.save(
            Conta.nova(
                new ContaDados(
                    "MP FIN057",
                    "Mercado Pago",
                    null,
                    "mp-057",
                    TipoConta.CARTEIRA_DIGITAL,
                    BigDecimal.ZERO,
                    LocalDate.of(2025, 1, 1))));
    categoria = categorias.save(Categoria.nova("Limpeza FIN057", GrupoCategoria.ORDINARIA, false));
    fornecedor =
        fornecedores.save(
            Fornecedor.novo(
                new FornecedorDados(
                    "Limpeza FIN057 LTDA",
                    "97458533000153",
                    TipoFornecedor.PJ,
                    categoria.getId(),
                    null,
                    SituacaoFornecedor.ATIVO),
                categoria,
                SituacaoFornecedor.ATIVO));
  }

  @Test
  void bloqueiaCriacaoEEdicaoEmDespesaEntradaTransferenciaEConciliacaoDeMesFechado() {
    // Cria registros em setembro/2026 antes de fechar o mês.
    usuarioAtual.definir(lancador);
    Despesa despesaSetembro = despesaService.lancar(dadosDespesa(MES_FECHADO, "NF-SET-1", null));
    Entrada entradaSetembro =
        entradaService.lancar(
            new EntradaDados(
                LocalDate.of(2026, 9, 10),
                contaA.getId(),
                "Assiscon",
                FormaRecebimento.PIX,
                OrigemEntrada.GARANTIDORA_REPASSE,
                "Repasse set",
                new BigDecimal("1000.00"),
                MES_FECHADO,
                null));

    usuarioAtual.definir(financeiro);
    String ofx =
        """
        OFXHEADER:100
        DATA:OFXSGML
        CHARSET:1252
        <OFX>
        <BANKMSGSRSV1><STMTTRNRS><STMTRS>
        <BANKACCTFROM><ACCTID>57001-1</ACCTID></BANKACCTFROM>
        <BANKTRANLIST>
        <STMTTRN><DTPOSTED>20260915100000[-3:BRT]<TRNAMT>-200.00<FITID>FIT-57-SET<MEMO>DEBITO SETEMBRO</STMTTRN>
        </BANKTRANLIST>
        </STMTRS></STMTTRNRS></BANKMSGSRSV1>
        </OFX>
        """;
    importacaoService.importar("set-57.ofx", ofx.getBytes(StandardCharsets.ISO_8859_1), null);
    LancamentoExtrato lancSetembro =
        lancamentos.findDetalhados(contaA.getId()).stream()
            .filter(l -> "FIT-57-SET".equals(l.getFitid()))
            .findFirst()
            .orElseThrow();

    // Fecha setembro/2026.
    fechamentos.save(
        Fechamento.fechar(MES_FECHADO, financeiro, OffsetDateTime.now(), "[]", "Fechamento teste"));

    // 1) Tentar criar ou editar despesa em mês fechado -> B09.
    usuarioAtual.definir(lancador);
    assertThatThrownBy(() -> despesaService.lancar(dadosDespesa(MES_FECHADO, "NF-SET-2", null)))
        .isInstanceOf(ValidacaoDespesaException.class)
        .satisfies(ex ->
            assertThat(((ValidacaoDespesaException) ex).getViolacoes())
                .anyMatch(v -> "B09".equals(v.regra())));

    assertThatThrownBy(() ->
            despesaService.alterar(
                despesaSetembro.getId(), dadosDespesa(MES_FECHADO, "NF-SET-1", null)))
        .isInstanceOf(ValidacaoDespesaException.class)
        .satisfies(ex ->
            assertThat(((ValidacaoDespesaException) ex).getViolacoes())
                .anyMatch(v -> "B09".equals(v.regra())));

    // Tentar criar despesa em mês aberto mas com data de pagamento em mês fechado -> B09.
    assertThatThrownBy(() ->
            despesaService.lancar(
                dadosDespesa(MES_ABERTO, "NF-OUT-PGSET", LocalDate.of(2026, 9, 25))))
        .isInstanceOf(ValidacaoDespesaException.class)
        .satisfies(ex ->
            assertThat(((ValidacaoDespesaException) ex).getViolacoes())
                .anyMatch(v -> "B09".equals(v.regra())));

    // Cancelar despesa de mês fechado -> bloqueado.
    assertThatThrownBy(() -> despesaService.cancelar(despesaSetembro.getId(), "Motivo"))
        .isInstanceOf(CampoInvalidoException.class)
        .hasMessageContaining("B09");

    // 2) Criar ou editar entrada em mês fechado -> bloqueado.
    assertThatThrownBy(() ->
            entradaService.lancar(
                new EntradaDados(
                    LocalDate.of(2026, 9, 20),
                    contaA.getId(),
                    "Morador",
                    FormaRecebimento.PIX,
                    OrigemEntrada.RESERVA_AREA_COMUM,
                    "Reserva",
                    new BigDecimal("100.00"),
                    MES_FECHADO,
                    null)))
        .isInstanceOf(CampoInvalidoException.class)
        .hasMessageContaining("B09");

    assertThatThrownBy(() ->
            entradaService.alterar(
                entradaSetembro.getId(),
                new EntradaDados(
                    LocalDate.of(2026, 9, 10),
                    contaA.getId(),
                    "Assiscon Editado",
                    FormaRecebimento.PIX,
                    OrigemEntrada.GARANTIDORA_REPASSE,
                    "Repasse set",
                    new BigDecimal("1000.00"),
                    MES_FECHADO,
                    null)))
        .isInstanceOf(CampoInvalidoException.class)
        .hasMessageContaining("B09");

    // 3) Criar transferência em mês fechado -> bloqueado.
    assertThatThrownBy(() ->
            transferenciaService.registrar(
                new TransferenciaDados(
                    LocalDate.of(2026, 9, 18),
                    MES_FECHADO,
                    contaA.getId(),
                    contaB.getId(),
                    new BigDecimal("150.00"),
                    BigDecimal.ZERO,
                    "Recarga",
                    null)))
        .isInstanceOf(CampoInvalidoException.class)
        .hasMessageContaining("B09");

    // 4) Alterar conciliação de lançamento de mês fechado -> bloqueado.
    usuarioAtual.definir(financeiro);
    assertThatThrownBy(() -> conciliacaoService.ignorarManual(lancSetembro.getId(), "Tentativa"))
        .isInstanceOf(CampoInvalidoException.class)
        .hasMessageContaining("B09");

    // 5) Mês aberto (outubro/2026) continua operando normalmente.
    usuarioAtual.definir(lancador);
    Despesa despesaOutubro = despesaService.lancar(dadosDespesa(MES_ABERTO, "NF-OUT-1", null));
    assertThat(despesaOutubro.getId()).isNotNull();
  }

  private DespesaDados dadosDespesa(LocalDate competencia, String nf, LocalDate dataPagamento) {
    return new DespesaDados(
        fornecedor.getId(),
        categoria.getId(),
        null,
        "Serviço limpeza " + nf,
        competencia,
        nf,
        competencia.plusDays(1),
        1,
        1,
        competencia.plusDays(10),
        dataPagamento,
        FormaPagamento.BOLETO,
        contaA.getId(),
        OrigemRecurso.PREVISAO_ORCAMENTARIA,
        new BigDecimal("200.00"),
        BigDecimal.ZERO,
        BigDecimal.ZERO,
        TipoGasto.FIXO,
        null,
        List.of(new AnexoComprovante(TipoComprovante.NF, new ArquivoEnviado("nf.pdf", PDF), null)));
  }
}
