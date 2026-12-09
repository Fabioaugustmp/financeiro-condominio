package br.com.condominio.financeiro.transparencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.condominio.financeiro.armazenamento.ArmazenamentoArquivos;
import br.com.condominio.financeiro.armazenamento.AssinadorUrlArquivo;
import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.conta.Conta;
import br.com.condominio.financeiro.cadastro.conta.ContaRepository;
import br.com.condominio.financeiro.cadastro.conta.TipoConta;
import br.com.condominio.financeiro.cadastro.fornecedor.Fornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.TipoFornecedor;
import br.com.condominio.financeiro.comum.AcessoNegadoException;
import br.com.condominio.financeiro.comum.Formatadores;
import br.com.condominio.financeiro.comum.RegistroNaoEncontradoException;
import br.com.condominio.financeiro.despesa.Comprovante;
import br.com.condominio.financeiro.despesa.ComprovanteRepository;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaRepository;
import br.com.condominio.financeiro.despesa.StatusDespesa;
import br.com.condominio.financeiro.entrada.Entrada;
import br.com.condominio.financeiro.entrada.EntradaRepository;
import br.com.condominio.financeiro.fechamento.Fechamento;
import br.com.condominio.financeiro.fechamento.FechamentoRepository;
import br.com.condominio.financeiro.fechamento.SaldoContaFechamento;
import br.com.condominio.financeiro.fechamento.SerializadorSaldosFechamento;
import br.com.condominio.financeiro.relatorio.FornecedoresContratosService;
import br.com.condominio.financeiro.relatorio.FundoReservaService;
import br.com.condominio.financeiro.relatorio.PrevistoRealizadoService;
import br.com.condominio.financeiro.relatorio.RelatorioFundoReserva;
import br.com.condominio.financeiro.relatorio.RelatorioPrevistoRealizado;
import br.com.condominio.financeiro.relatorio.ResumoContratoRelatorio;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Testes unitários do {@link TransparenciaService} (FIN-067, FIN-078). */
@ExtendWith(MockitoExtension.class)
class TransparenciaServiceTest {

  private static final Clock CLOCK =
      Clock.fixed(Instant.parse("2026-11-16T12:00:00Z"), ZoneId.of("America/Sao_Paulo"));

  @Mock FechamentoRepository fechamentos;
  @Mock DespesaRepository despesas;
  @Mock ComprovanteRepository comprovantes;
  @Mock EntradaRepository entradas;
  @Mock ContaRepository contas;
  @Mock PrevistoRealizadoService previstoRealizadoService;
  @Mock FundoReservaService fundoReservaService;
  @Mock FornecedoresContratosService contratosService;
  @Mock ArmazenamentoArquivos armazenamento;

  private AssinadorUrlArquivo assinador;
  private TransparenciaService service;

  @BeforeEach
  void setUp() {
    assinador = new AssinadorUrlArquivo("segredo-teste-unit".getBytes(StandardCharsets.UTF_8));
    service =
        new TransparenciaService(
            fechamentos,
            despesas,
            comprovantes,
            entradas,
            contas,
            previstoRealizadoService,
            fundoReservaService,
            contratosService,
            armazenamento,
            assinador,
            new Formatadores(),
            CLOCK);
  }

  @Test
  void retornaNuloSemMesesAssinadosE404ParaMesNaoAssinado() {
    when(fechamentos.findAssinados()).thenReturn(List.of());
    assertThat(service.montar(null, null)).isNull();
    assertThatThrownBy(() -> service.montar(YearMonth.of(2026, 10), null))
        .isInstanceOf(RegistroNaoEncontradoException.class);
  }

  @Test
  void anonimizaFornecedorMoradorEMontaSaldosDoFechamento() {
    Usuario fin = Usuario.novo("fin@cond.com", "Fin", Perfil.FINANCEIRO);
    Usuario rev = Usuario.novo("rev@cond.com", "Rev", Perfil.REVISOR);
    String saldosJson =
        SerializadorSaldosFechamento.serializar(
            List.of(
                new SaldoContaFechamento(
                    1L,
                    "Sicoob conta corrente",
                    new BigDecimal("21689.26"),
                    new BigDecimal("21689.26"),
                    BigDecimal.ZERO),
                new SaldoContaFechamento(
                    2L,
                    "Aplicação do fundo de reserva",
                    new BigDecimal("150000.00"),
                    new BigDecimal("150000.00"),
                    BigDecimal.ZERO)));
    Fechamento f =
        Fechamento.fechar(
            LocalDate.of(2026, 10, 1),
            fin,
            OffsetDateTime.of(2026, 11, 5, 10, 0, 0, 0, ZoneOffset.UTC),
            saldosJson,
            null);
    f.assinar(rev, OffsetDateTime.of(2026, 11, 6, 10, 0, 0, 0, ZoneOffset.UTC), null);

    when(fechamentos.findAssinados()).thenReturn(List.of(f));

    Conta c1 = mock(Conta.class);
    when(c1.getId()).thenReturn(1L);
    when(c1.getTipo()).thenReturn(TipoConta.CORRENTE);
    Conta c2 = mock(Conta.class);
    when(c2.getId()).thenReturn(2L);
    when(c2.getTipo()).thenReturn(TipoConta.APLICACAO_FUNDO_RESERVA);
    when(contas.findAll()).thenReturn(List.of(c1, c2));

    Entrada adiantamento = mock(Entrada.class);
    when(adiantamento.getValor()).thenReturn(new BigDecimal("10000.00"));
    when(adiantamento.isDivida()).thenReturn(true);
    when(entradas.findNoPeriodoParaRelatorio(any(), any())).thenReturn(List.of(adiantamento));

    YearMonth out = YearMonth.of(2026, 10);
    RelatorioPrevistoRealizado prMes =
        new RelatorioPrevistoRealizado(
            out,
            out,
            List.of(out),
            List.of(),
            List.of(),
            BigDecimal.ZERO,
            new BigDecimal("1000.00"),
            new BigDecimal("1000.00"),
            null);
    when(previstoRealizadoService.calcularSemPerfil(out, out)).thenReturn(prMes);
    when(previstoRealizadoService.calcularSemPerfil(YearMonth.of(2025, 11), out))
        .thenReturn(
            new RelatorioPrevistoRealizado(
                YearMonth.of(2025, 11),
                out,
                List.of(),
                List.of(),
                List.of(),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                null));
    when(fundoReservaService.calcularSemPerfil(YearMonth.of(2025, 11), out))
        .thenReturn(
            new RelatorioFundoReserva(
                YearMonth.of(2025, 11),
                out,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                List.of(),
                List.of(),
                List.of()));
    when(despesas.somarValorLiquidoPagoNoPeriodo(any(), any()))
        .thenReturn(new BigDecimal("800.00"));
    when(despesas.somarPagoPorCategoriaNoPeriodo(any(), any())).thenReturn(List.of());
    when(contratosService.listarContratosVigentesSemPerfil())
        .thenReturn(
            List.of(
                new ResumoContratoRelatorio(
                    1L,
                    "Guardia",
                    "Mão de obra",
                    "Mão de obra",
                    null,
                    new BigDecimal("73211.08"),
                    new BigDecimal("66675.00"),
                    new BigDecimal("73211.08"),
                    new BigDecimal("9.8"),
                    LocalDate.of(2026, 1, 1),
                    "R$ 66.675,00 → R$ 73.211,08",
                    "Sem registro",
                    true,
                    null,
                    null,
                    null)));

    Fornecedor morador = mock(Fornecedor.class);
    when(morador.getTipo()).thenReturn(TipoFornecedor.MORADOR);
    Categoria catReembolso = mock(Categoria.class);
    when(catReembolso.getNome()).thenReturn("Reembolso a moradores");
    Despesa despMorador = mock(Despesa.class);
    when(despMorador.getId()).thenReturn(50L);
    when(despMorador.getFornecedor()).thenReturn(morador);
    when(despMorador.getCategoria()).thenReturn(catReembolso);
    when(despMorador.getDataPagamento()).thenReturn(LocalDate.of(2026, 10, 12));
    when(despMorador.getValorLiquido()).thenReturn(new BigDecimal("42.64"));

    when(despesas.findPagasDetalhadasNoPeriodo(any(), any())).thenReturn(List.of(despMorador));
    when(comprovantes.findByDespesaIdInOrderByIdAsc(List.of(50L))).thenReturn(List.of());

    PainelPublico painel = service.montar(out, null);

    assertThat(painel.saldoFundoReserva()).isEqualByComparingTo("150000.00");
    assertThat(painel.saldoTotalContas()).isEqualByComparingTo("171689.26");
    assertThat(painel.totalAdiantamentoGarantidora()).isEqualByComparingTo("10000.00");
    assertThat(painel.comparacaoMesAnterior()).isEqualTo("R$ 200,00 acima de setembro");
    assertThat(painel.contratos()).hasSize(1);
    assertThat(painel.contratos().get(0).ultimoReajuste()).isEqualTo("+9,8% em 01/2026");
    assertThat(painel.despesasDoMes()).hasSize(1);
    assertThat(painel.despesasDoMes().get(0).fornecedorNome())
        .isEqualTo(TransparenciaService.ROTULO_REEMBOLSO_MORADOR);
  }

  @Test
  void comprovanteAssinadoValidaAssinaturaExpiracaoEMesAssinado() {
    String chave = "a".repeat(64) + ".pdf";
    long expValido = CLOCK.instant().plusSeconds(600).getEpochSecond();
    String sigValida = assinador.assinar(chave, expValido);

    // Adulterada -> AcessoNegadoException (403)
    assertThatThrownBy(() -> service.abrirComprovanteAssinado(chave, expValido, "invalida"))
        .isInstanceOf(AcessoNegadoException.class);

    // Expirada -> AcessoNegadoException (403)
    long expPassado = CLOCK.instant().minusSeconds(60).getEpochSecond();
    String sigExpirada = assinador.assinar(chave, expPassado);
    assertThatThrownBy(() -> service.abrirComprovanteAssinado(chave, expPassado, sigExpirada))
        .isInstanceOf(AcessoNegadoException.class);

    Despesa d = mock(Despesa.class);
    when(d.isTransferenciaMigrada()).thenReturn(false);
    when(d.getStatus()).thenReturn(StatusDespesa.CONCILIADA);
    when(d.getDataPagamento()).thenReturn(LocalDate.of(2026, 10, 15));

    Comprovante c = mock(Comprovante.class);
    when(c.getDespesa()).thenReturn(d);
    when(comprovantes.findDetalhadosComDespesaPorArquivoChave(chave)).thenReturn(List.of(c));

    // Mês não assinado -> 404
    when(fechamentos.findByMes(LocalDate.of(2026, 10, 1))).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.abrirComprovanteAssinado(chave, expValido, sigValida))
        .isInstanceOf(RegistroNaoEncontradoException.class);

    // Mês assinado + URL válida -> devolve bytes
    Fechamento assinado = mock(Fechamento.class);
    when(assinado.isAssinado()).thenReturn(true);
    when(fechamentos.findByMes(LocalDate.of(2026, 10, 1))).thenReturn(Optional.of(assinado));
    when(armazenamento.abrir(chave)).thenReturn("PDF".getBytes(StandardCharsets.UTF_8));

    assertThat(service.abrirComprovanteAssinado(chave, expValido, sigValida).conteudo())
        .isEqualTo("PDF".getBytes(StandardCharsets.UTF_8));
  }
}
