package br.com.condominio.financeiro.comum;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class FormatadoresTest {

  private final Formatadores fmt = new Formatadores();

  @Test
  void dinheiroComMilharEDoisDecimais() {
    assertThat(fmt.dinheiro(new BigDecimal("73211.08"))).isEqualTo("R$ 73.211,08");
  }

  @Test
  void dinheiroNegativoTemSinalAntesDoRs() {
    assertThat(fmt.dinheiro(new BigDecimal("-1250"))).isEqualTo("-R$ 1.250,00");
  }

  @Test
  void dinheiroZeroENuloNaoQuebram() {
    assertThat(fmt.dinheiro(BigDecimal.ZERO)).isEqualTo("R$ 0,00");
    assertThat(fmt.dinheiro(new BigDecimal("-0.00"))).isEqualTo("R$ 0,00");
    assertThat(fmt.dinheiro(null)).isEmpty();
  }

  @Test
  void dinheiroArredondaPelaRegraHalfEven() {
    assertThat(fmt.dinheiro(new BigDecimal("2.345"))).isEqualTo("R$ 2,34");
    assertThat(fmt.dinheiro(new BigDecimal("2.355"))).isEqualTo("R$ 2,36");
  }

  @Test
  void dataEmDiaMesEAno() {
    assertThat(fmt.data(LocalDate.of(2026, 10, 16))).isEqualTo("16/10/2026");
    assertThat(fmt.data(null)).isEmpty();
  }

  @Test
  void competenciaMostraMesEAno() {
    assertThat(fmt.competencia(LocalDate.of(2026, 10, 1))).isEqualTo("10/2026");
    assertThat(fmt.competencia(null)).isEmpty();
  }

  @Test
  void dataHoraConvertePara_SaoPaulo() {
    // 17:32 UTC é 14:32 em São Paulo (UTC-3, sem horário de verão desde 2019).
    OffsetDateTime momento = OffsetDateTime.of(2026, 10, 16, 17, 32, 0, 0, ZoneOffset.UTC);
    assertThat(fmt.dataHora(momento)).isEqualTo("16/10/2026 14:32");
  }

  @Test
  void mesAnoEPercentualEmPtBr() {
    assertThat(fmt.mesAno(java.time.YearMonth.of(2026, 10))).isEqualTo("Outubro/2026");
    assertThat(fmt.mesAno(null)).isEmpty();
    assertThat(fmt.percentual(new BigDecimal("4.44"))).isEqualTo("4,4%");
    assertThat(fmt.percentual(new BigDecimal("100"))).isEqualTo("100,0%");
    assertThat(fmt.percentual(null)).isEmpty();
  }
}
