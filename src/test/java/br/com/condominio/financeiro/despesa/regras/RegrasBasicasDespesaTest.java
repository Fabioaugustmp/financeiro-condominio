package br.com.condominio.financeiro.despesa.regras;

import static br.com.condominio.financeiro.config.RelogioConfig.FUSO;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.condominio.financeiro.despesa.DespesaService;
import br.com.condominio.financeiro.despesa.FormaPagamento;
import br.com.condominio.financeiro.despesa.OrigemRecurso;
import br.com.condominio.financeiro.despesa.StatusDespesa;
import br.com.condominio.financeiro.despesa.TipoGasto;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Testes unitários das regras B01, B02, B03 e B05 (FIN-025), reproduzindo os casos reais de {@code
 * docs/ACHADOS.md}: D0048, D0059, D0300, D0349, D0163, D0182, D0328 e D0504.
 */
class RegrasBasicasDespesaTest {

  private static final Clock RELOGIO_FIXO =
      Clock.fixed(Instant.parse("2026-11-16T15:00:00Z"), FUSO);

  private final RegraB01ValorPositivo b01 = new RegraB01ValorPositivo();
  private final RegraB02ValorTotalCalculado b02 = new RegraB02ValorTotalCalculado();
  private final RegraB03DatasNoIntervalo b03 = new RegraB03DatasNoIntervalo(RELOGIO_FIXO);
  private final RegraB05ParcelaNoIntervalo b05 = new RegraB05ParcelaNoIntervalo();

  private static ContextoDespesa contexto(
      BigDecimal liquido,
      BigDecimal iss,
      BigDecimal federal,
      BigDecimal total,
      LocalDate dataLancamento,
      LocalDate competencia,
      LocalDate nfData,
      LocalDate vencimento,
      LocalDate dataPagamento,
      int parcela,
      int totalParcelas) {
    return new ContextoDespesa(
        null,
        null,
        StatusDespesa.LANCADA,
        dataLancamento,
        null,
        null,
        null,
        null,
        "Despesa teste",
        competencia,
        "123",
        nfData,
        parcela,
        totalParcelas,
        vencimento,
        dataPagamento,
        FormaPagamento.BOLETO,
        OrigemRecurso.SALDO_EM_CONTA,
        liquido,
        iss,
        federal,
        total,
        TipoGasto.EVENTUAL,
        null,
        List.of(),
        false);
  }

  @Test
  void b01_D0300_bloqueiaValorLiquidoZeradoNegativoERetencoesNegativas() {
    ContextoDespesa zerado =
        contexto(
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            LocalDate.of(2026, 4, 27),
            LocalDate.of(2026, 4, 1),
            null,
            null,
            LocalDate.of(2026, 4, 27),
            1,
            1);
    ContextoDespesa negativo =
        contexto(
            new BigDecimal("-10.00"),
            new BigDecimal("-1.00"),
            new BigDecimal("-2.00"),
            new BigDecimal("-13.00"),
            LocalDate.of(2026, 4, 27),
            LocalDate.of(2026, 4, 1),
            null,
            null,
            null,
            1,
            1);
    ContextoDespesa valido =
        contexto(
            new BigDecimal("113.20"),
            new BigDecimal("9419.00"),
            BigDecimal.ZERO,
            new BigDecimal("9532.20"),
            LocalDate.of(2026, 4, 27),
            LocalDate.of(2026, 4, 1),
            null,
            null,
            LocalDate.of(2026, 4, 27),
            1,
            1);

    assertThat(b01.codigo()).isEqualTo("B01");
    assertThat(b01.avaliar(zerado))
        .extracting(ViolacaoRegra::campo)
        .containsExactly("valorLiquido");
    assertThat(b01.avaliar(negativo))
        .extracting(ViolacaoRegra::campo)
        .containsExactly("valorLiquido", "issRetido", "federalRetido");
    assertThat(b01.avaliar(valido)).isEmpty();
  }

  @Test
  void b02_D0048_D0059_D0300_D0349_calculaTotalEBloqueiaTotalDivergenteOuZerado() {
    // D0059 e D0349 (valor total digitado como texto na planilha antiga): o sistema calcula sempre.
    BigDecimal totalD0059 =
        DespesaService.calcularValorTotal(
            new BigDecimal("9607.36"), BigDecimal.ZERO, BigDecimal.ZERO);
    BigDecimal totalD0349 =
        DespesaService.calcularValorTotal(
            new BigDecimal("33109.76"), BigDecimal.ZERO, BigDecimal.ZERO);
    assertThat(totalD0059).isEqualByComparingTo("9607.36");
    assertThat(totalD0349).isEqualByComparingTo("33109.76");

    // D0048: líquido 282,24 + 0 + 0, mas total na planilha era 282,84.
    ContextoDespesa d0048 =
        contexto(
            new BigDecimal("282.24"),
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            new BigDecimal("282.84"),
            LocalDate.of(2025, 12, 3),
            LocalDate.of(2025, 10, 1),
            LocalDate.of(2025, 11, 24),
            null,
            LocalDate.of(2025, 11, 24),
            1,
            1);

    // D0300: líquido 113,20 + ISS 9.419,00, mas total veio 0,00.
    ContextoDespesa d0300 =
        contexto(
            new BigDecimal("113.20"),
            new BigDecimal("9419.00"),
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            LocalDate.of(2026, 4, 27),
            LocalDate.of(2026, 4, 1),
            null,
            null,
            LocalDate.of(2026, 4, 27),
            1,
            1);

    // D0059 com total calculado pelo sistema passa sem erro.
    ContextoDespesa d0059Correto =
        contexto(
            new BigDecimal("9607.36"),
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            totalD0059,
            LocalDate.of(2025, 12, 3),
            LocalDate.of(2025, 10, 1),
            LocalDate.of(2025, 12, 1),
            null,
            LocalDate.of(2025, 12, 1),
            11,
            48);

    assertThat(b02.codigo()).isEqualTo("B02");
    assertThat(b02.avaliar(d0048)).extracting(ViolacaoRegra::campo).containsExactly("valorTotal");
    assertThat(b02.avaliar(d0300)).extracting(ViolacaoRegra::campo).containsExactly("valorTotal");
    assertThat(b02.avaliar(d0059Correto)).isEmpty();
  }

  @ParameterizedTest(name = "B03 bloqueia data impossível de {0} (ano {1})")
  @CsvSource({
    "D0163, 226, 2, 4, dataPagamento",
    "D0182, 252, 2, 18, nfData",
    "D0328, 26, 5, 18, nfData",
    "D0504, 202, 9, 30, nfData"
  })
  void b03_D0163_D0182_D0328_D0504_bloqueiaDatasImpossiveisDaPlanilha(
      String idAchado, int ano, int mes, int dia, String campoEsperado) {
    LocalDate dataImpossivel = LocalDate.of(ano, mes, dia);
    LocalDate nfData = "nfData".equals(campoEsperado) ? dataImpossivel : LocalDate.of(2026, 2, 4);
    LocalDate dataPagamento =
        "dataPagamento".equals(campoEsperado) ? dataImpossivel : LocalDate.of(2026, 2, 18);

    ContextoDespesa ctx =
        contexto(
            new BigDecimal("185.00"),
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            new BigDecimal("185.00"),
            LocalDate.of(2026, 3, 2),
            LocalDate.of(2026, 2, 1),
            nfData,
            null,
            dataPagamento,
            1,
            1);

    assertThat(b03.codigo()).isEqualTo("B03");
    assertThat(b03.avaliar(ctx))
        .as("Achado %s", idAchado)
        .extracting(ViolacaoRegra::campo)
        .containsExactly(campoEsperado);
  }

  @Test
  void b03_respeitaLimitesExatosDe2020EHojeMais365Dias() {
    LocalDate limiteSuperior = LocalDate.of(2026, 11, 16).plusDays(365);

    ContextoDespesa nosLimites =
        contexto(
            new BigDecimal("100.00"),
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            new BigDecimal("100.00"),
            LocalDate.of(2020, 1, 1),
            LocalDate.of(2020, 1, 1),
            LocalDate.of(2020, 1, 1),
            limiteSuperior,
            limiteSuperior,
            1,
            1);

    ContextoDespesa foraDosLimites =
        contexto(
            new BigDecimal("100.00"),
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            new BigDecimal("100.00"),
            LocalDate.of(2019, 12, 31),
            LocalDate.of(2026, 11, 1),
            null,
            limiteSuperior.plusDays(1),
            null,
            1,
            1);

    assertThat(b03.avaliar(nosLimites)).isEmpty();
    assertThat(b03.avaliar(foraDosLimites))
        .extracting(ViolacaoRegra::campo)
        .containsExactly("dataLancamento", "vencimento");
  }

  @Test
  void b05_bloqueiaParcelaMenorQueUmOuMaiorQueTotal() {
    ContextoDespesa parcelaZero =
        contexto(
            new BigDecimal("100.00"),
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            new BigDecimal("100.00"),
            LocalDate.of(2026, 11, 16),
            LocalDate.of(2026, 11, 1),
            null,
            null,
            null,
            0,
            3);
    ContextoDespesa parcelaMaior =
        contexto(
            new BigDecimal("100.00"),
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            new BigDecimal("100.00"),
            LocalDate.of(2026, 11, 16),
            LocalDate.of(2026, 11, 1),
            null,
            null,
            null,
            4,
            3);
    ContextoDespesa totalZero =
        contexto(
            new BigDecimal("100.00"),
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            new BigDecimal("100.00"),
            LocalDate.of(2026, 11, 16),
            LocalDate.of(2026, 11, 1),
            null,
            null,
            null,
            0,
            0);
    ContextoDespesa valida =
        contexto(
            new BigDecimal("100.00"),
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            new BigDecimal("100.00"),
            LocalDate.of(2026, 11, 16),
            LocalDate.of(2026, 11, 1),
            null,
            null,
            null,
            22,
            36);

    assertThat(b05.codigo()).isEqualTo("B05");
    assertThat(b05.avaliar(parcelaZero))
        .extracting(ViolacaoRegra::campo)
        .containsExactly("parcela");
    assertThat(b05.avaliar(parcelaMaior))
        .extracting(ViolacaoRegra::campo)
        .containsExactly("parcela");
    assertThat(b05.avaliar(totalZero))
        .extracting(ViolacaoRegra::campo)
        .containsExactly("totalParcelas", "parcela");
    assertThat(b05.avaliar(valida)).isEmpty();
  }
}
