package br.com.condominio.financeiro.transparencia;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class ContratoPublicoTest {

  private static ContratoPublico contrato(Integer restantes, Integer totais) {
    return new ContratoPublico(
        "New Line", "Monitoramento", new BigDecimal("18450.00"), "Sem reajuste", restantes, totais);
  }

  @Test
  void contratoComPrazoMostraRestantesDoTotal() {
    assertThat(contrato(14, 24).parcelasTexto()).isEqualTo("14 de 24");
  }

  @Test
  void contratoSemParcelasEhContinuo() {
    assertThat(contrato(null, null).parcelasTexto()).isEqualTo("Contínuo");
  }

  @Test
  void semTotalMostraSoAsRestantes() {
    assertThat(contrato(6, null).parcelasTexto()).isEqualTo("6");
  }
}
