package br.com.condominio.financeiro.alerta;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.categoria.GrupoCategoria;
import br.com.condominio.financeiro.cadastro.fornecedor.Fornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorDados;
import br.com.condominio.financeiro.cadastro.fornecedor.SituacaoFornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.TipoFornecedor;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaDados;
import br.com.condominio.financeiro.despesa.FormaPagamento;
import br.com.condominio.financeiro.despesa.OrigemRecurso;
import br.com.condominio.financeiro.despesa.StatusDespesa;
import br.com.condominio.financeiro.despesa.TipoGasto;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Testes unitários das regras A01, A02 e A05 (FIN-035) usando os casos reais de {@code
 * docs/ACHADOS.md}: D0158, D0177, D0187, D0220 (A01); D0090, D0365 (A02); D0151, D0225, D0269
 * (A05).
 */
class RegrasAlertaA01A02A05Test {

  private final RegraA01NfDepoisDoPagamento a01 = new RegraA01NfDepoisDoPagamento();
  private final RegraA02NfAntigaAVista a02 = new RegraA02NfAntigaAVista();
  private final RegraA05CompetenciaDivergenteNoTexto a05 =
      new RegraA05CompetenciaDivergenteNoTexto();

  private static Despesa despesa(
      String codigo,
      String descricao,
      LocalDate competencia,
      LocalDate nfData,
      LocalDate dataPagamento,
      int parcela,
      int totalParcelas) {
    Categoria cat = Categoria.nova("Ordinária", GrupoCategoria.ORDINARIA, false);
    Fornecedor forn =
        Fornecedor.novo(
            new FornecedorDados(
                "Fornecedor", null, TipoFornecedor.PJ, null, null, SituacaoFornecedor.ATIVO),
            cat,
            SituacaoFornecedor.ATIVO);
    DespesaDados dados =
        new DespesaDados(
            null,
            null,
            null,
            descricao,
            competencia,
            "NF-1",
            nfData,
            parcela,
            totalParcelas,
            dataPagamento,
            dataPagamento,
            FormaPagamento.BOLETO,
            null,
            OrigemRecurso.SALDO_EM_CONTA,
            new BigDecimal("1000.00"),
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            TipoGasto.EVENTUAL,
            null,
            List.of());
    return Despesa.nova(
        codigo,
        LocalDate.of(2026, 3, 1),
        null,
        forn,
        cat,
        null,
        null,
        dados,
        new BigDecimal("1000.00"),
        StatusDespesa.LANCADA);
  }

  @ParameterizedTest(name = "A01 dispara para {0} (NF {1} após pagamento {2})")
  @CsvSource({
    "D0158, 2026-12-30, 2026-02-02",
    "D0177, 2026-07-23, 2026-02-18",
    "D0187, 2026-12-03, 2026-02-18",
    "D0220, 2026-03-26, 2026-03-16"
  })
  void a01_D0158_D0177_D0187_D0220_disparaQuandoNfEmitidaMaisDe7DiasDepoisDoPagamento(
      String codigo, LocalDate nfData, LocalDate dataPagamento) {
    Despesa d =
        despesa(
            codigo,
            "Despesa " + codigo,
            dataPagamento.withDayOfMonth(1),
            nfData,
            dataPagamento,
            1,
            1);

    assertThat(a01.codigo()).isEqualTo("A01");
    assertThat(a01.avaliar(d))
        .hasSize(1)
        .first()
        .satisfies(alerta -> assertThat(alerta.regra()).isEqualTo("A01"));
  }

  @Test
  void a01_naoDisparaDentroDeSeteDiasOuSemDatas() {
    Despesa seteDias =
        despesa(
            "D1",
            "Dentro do limite",
            LocalDate.of(2026, 3, 1),
            LocalDate.of(2026, 3, 23),
            LocalDate.of(2026, 3, 16),
            1,
            1);
    Despesa nfAntes =
        despesa(
            "D2",
            "NF anterior",
            LocalDate.of(2026, 3, 1),
            LocalDate.of(2026, 3, 10),
            LocalDate.of(2026, 3, 16),
            1,
            1);
    Despesa semNf =
        despesa("D3", "Sem NF", LocalDate.of(2026, 3, 1), null, LocalDate.of(2026, 3, 16), 1, 1);

    assertThat(a01.avaliar(seteDias)).isEmpty();
    assertThat(a01.avaliar(nfAntes)).isEmpty();
    assertThat(a01.avaliar(semNf)).isEmpty();
  }

  @ParameterizedTest(name = "A02 dispara para {0} (NF {1} em pagamento à vista {2})")
  @CsvSource({"D0090, 2025-01-06, 2025-12-16", "D0365, 2024-12-03, 2026-06-16"})
  void a02_D0090_D0365_disparaParaNfComMaisDe180DiasAVista(
      String codigo, LocalDate nfData, LocalDate dataPagamento) {
    Despesa d =
        despesa(
            codigo,
            "Despesa " + codigo,
            dataPagamento.withDayOfMonth(1),
            nfData,
            dataPagamento,
            1,
            1);

    assertThat(a02.codigo()).isEqualTo("A02");
    assertThat(a02.avaliar(d))
        .hasSize(1)
        .first()
        .satisfies(alerta -> assertThat(alerta.regra()).isEqualTo("A02"));
  }

  @Test
  void a02_naoDisparaQuandoParceladoOuAte180Dias() {
    Despesa parcelada =
        despesa(
            "D1",
            "Parcela 22 de 36",
            LocalDate.of(2026, 6, 1),
            LocalDate.of(2024, 12, 3),
            LocalDate.of(2026, 6, 16),
            22,
            36);
    Despesa exatamente180 =
        despesa(
            "D2",
            "Exatamente 180 dias",
            LocalDate.of(2026, 6, 1),
            LocalDate.of(2026, 6, 16).minusDays(180),
            LocalDate.of(2026, 6, 16),
            1,
            1);

    assertThat(a02.avaliar(parcelada)).isEmpty();
    assertThat(a02.avaliar(exatamente180)).isEmpty();
  }

  @ParameterizedTest(name = "A05 dispara para {0} quando texto cita competência divergente")
  @CsvSource({
    "D0151, PARCELA (PARTE 02) DE JANEIRO/2025 DAS OBRAS DE COBERTURA, 2026-01-01, 2026-01-19",
    "D0225, HONORARIOS COLABORADORES CONDOMINIO 02-2025, 2026-02-01, 2026-03-16",
    "D0269, HONORARIOS COLABORADORES CONDOMINIO 03-2025, 2026-03-01, 2026-04-16"
  })
  void a05_D0151_D0225_D0269_disparaQuandoCompetenciaNoTextoDifereDoCampo(
      String codigo, String descricao, LocalDate competencia, LocalDate dataPagamento) {
    Despesa d = despesa(codigo, descricao, competencia, dataPagamento, dataPagamento, 1, 1);

    assertThat(a05.codigo()).isEqualTo("A05");
    assertThat(a05.avaliar(d))
        .hasSize(1)
        .first()
        .satisfies(alerta -> assertThat(alerta.regra()).isEqualTo("A05"));
  }

  @Test
  void a05_tambemDetectaAnoIncompativelComPagamentoNaMigracaoENaoDaFalsoPositivoEmDataCompleta() {
    // Como em D0225 na planilha migrada (campo competência também veio como 2025-02, pago em
    // mar/2026).
    Despesa d0225Migrado =
        despesa(
            "D0225",
            "HONORARIOS COLABORADORES CONDOMINIO 02-2025",
            LocalDate.of(2025, 2, 1),
            LocalDate.of(2026, 3, 2),
            LocalDate.of(2026, 3, 16),
            1,
            1);
    assertThat(a05.avaliar(d0225Migrado)).hasSize(1);

    // Descrição coerente com a competência e pagamento no mês seguinte: sem alerta.
    Despesa coerente =
        despesa(
            "D0001",
            "FATURA DE CONSUMO DO GAS DO SALAO DE FESTAS - 10/2025",
            LocalDate.of(2025, 10, 1),
            LocalDate.of(2025, 10, 21),
            LocalDate.of(2025, 11, 4),
            1,
            1);
    assertThat(a05.avaliar(coerente)).isEmpty();

    // Data completa DD/MM/YYYY na descrição não deve ser confundida com competência MM/YYYY.
    Despesa comDataCompleta =
        despesa(
            "D10",
            "NF 161822 de 03/12/2024 - parcela mensal",
            LocalDate.of(2026, 6, 1),
            LocalDate.of(2024, 12, 3),
            LocalDate.of(2026, 6, 16),
            22,
            36);
    assertThat(a05.avaliar(comDataCompleta)).isEmpty();
  }
}
