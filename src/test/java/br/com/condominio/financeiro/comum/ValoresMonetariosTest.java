package br.com.condominio.financeiro.comum;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** FIN-095: valores em reais digitados como a pessoa está acostumada. */
class ValoresMonetariosTest {

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {
        "150,00|150.00",
        "150|150.00",
        "150.00|150.00",
        "150.5|150.50",
        "1.500|1500.00",
        "1.234,56|1234.56",
        "1.234.567,8|1234567.80",
        "R$ 6.067,75|6067.75",
        "R$ 1.000,00|1000.00",
        "0,005|0.00",
        "0,015|0.02",
        "-10,00|-10.00"
      })
  void leValorNoFormatoBrasileiroOuComPontoDecimal(String texto, String esperado) {
    assertThat(ValoresMonetarios.ler(texto)).isEqualByComparingTo(new BigDecimal(esperado));
    assertThat(ValoresMonetarios.ler(texto).scale()).isEqualTo(2);
  }

  @Test
  void vazioViraNulo() {
    assertThat(ValoresMonetarios.ler(null)).isNull();
    assertThat(ValoresMonetarios.ler("  ")).isNull();
    assertThat(ValoresMonetarios.ler("R$ ")).isNull();
  }

  @ParameterizedTest
  @ValueSource(strings = {"abc", "1,2,3", "12a", "1.2.3", "--5"})
  void textoQueNaoEValorERecusado(String texto) {
    assertThatThrownBy(() -> ValoresMonetarios.ler(texto))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void escreveNoFormatoBrasileiro() {
    assertThat(ValoresMonetarios.escrever(new BigDecimal("6067.75"))).isEqualTo("6.067,75");
    assertThat(ValoresMonetarios.escrever(new BigDecimal("150"))).isEqualTo("150,00");
    assertThat(ValoresMonetarios.escrever(null)).isEmpty();
  }
}
