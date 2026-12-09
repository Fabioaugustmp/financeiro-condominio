package br.com.condominio.financeiro.painel;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Somas de apoio da tela Início (FIN-092). */
class PainelInicioTest {

  @Test
  void seisMaioresCategoriasUmaAUmaEORestoSomadoComPercentualSobreOPago() {
    List<GastoCategoria> gastos = new ArrayList<>();
    for (int i = 1; i <= 8; i++) {
      gastos.add(gasto("Categoria " + i, String.valueOf(1000 - i * 100)));
    }
    // 900+800+700+600+500+400 = 3900 nas principais; 300+200 = 500 nas outras
    PainelInicio painel = painel("10000.00", gastos, List.of(), List.of());

    assertThat(painel.gastosPrincipais()).hasSize(6);
    assertThat(painel.gastosPrincipais().get(0).categoriaNome()).isEqualTo("Categoria 1");
    assertThat(painel.outrasCategorias().quantidade()).isEqualTo(2);
    assertThat(painel.outrasCategorias().valor()).isEqualByComparingTo("500.00");
    assertThat(painel.outrasCategorias().percentual()).isEqualByComparingTo("5.0");
    assertThat(painel.totalPorCategoria()).isEqualByComparingTo("4400.00");
  }

  @Test
  void semOutrasQuandoTodasAsCategoriasCabem() {
    PainelInicio painel =
        painel(
            "100.00", List.of(gasto("Água", "60.00"), gasto("Luz", "40.00")), List.of(), List.of());

    assertThat(painel.gastosPrincipais()).hasSize(2);
    assertThat(painel.outrasCategorias()).isNull();
  }

  @Test
  void totalDasParcelasIgnoraParcelaPrevistaSemValor() {
    List<ParcelaVencendo> parcelas =
        List.of(
            parcela(new BigDecimal("6067.75")), parcela(new BigDecimal("19530.00")), parcela(null));

    assertThat(painel("0.00", List.of(), List.of(), parcelas).totalParcelasVencendo())
        .isEqualByComparingTo("25597.75");
  }

  @Test
  void soPendenciaComAlertaEQuantidadeViraFaixaUrgente() {
    List<PendenciaInicio> pendencias =
        List.of(
            new PendenciaInicio(
                "Aguardando sua aprovação", 4, null, "/a-aprovar", "Ver fila", false),
            new PendenciaInicio(
                "Saídas do banco sem lançamento", 1, null, "/conciliacao", "Conferir", true),
            new PendenciaInicio("Alertas sem resposta", 0, null, "/alertas", "Ver alertas", true));

    assertThat(painel("0.00", List.of(), pendencias, List.of()).pendenciasUrgentes())
        .extracting(PendenciaInicio::rotulo)
        .containsExactly("Saídas do banco sem lançamento");
  }

  private static GastoCategoria gasto(String nome, String valor) {
    return new GastoCategoria(1L, nome, new BigDecimal(valor), BigDecimal.ZERO, BigDecimal.ZERO);
  }

  private static ParcelaVencendo parcela(BigDecimal valor) {
    return new ParcelaVencendo(
        "Fornecedor", "Contrato", "1 de 12", LocalDate.of(2026, 11, 16), valor, "/", false);
  }

  private static PainelInicio painel(
      String pagoNoMes,
      List<GastoCategoria> gastos,
      List<PendenciaInicio> pendencias,
      List<ParcelaVencendo> parcelas) {
    BigDecimal zero = new BigDecimal("0.00");
    return new PainelInicio(
        YearMonth.of(2026, 10),
        new BigDecimal(pagoNoMes),
        zero,
        "",
        null,
        null,
        zero,
        BigDecimal.ZERO,
        zero,
        pendencias,
        0,
        0,
        gastos,
        parcelas);
  }
}
