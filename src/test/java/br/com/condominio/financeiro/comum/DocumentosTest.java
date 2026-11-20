package br.com.condominio.financeiro.comum;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DocumentosTest {

  @Test
  void cnpjValidoEAceito() {
    assertThat(Documentos.valido("97458533000153")).isTrue();
    assertThat(Documentos.valido("97.458.533/0001-53")).isTrue();
  }

  @Test
  void cnpjComDigitoErradoERecusado() {
    assertThat(Documentos.valido("97458533000154")).isFalse();
  }

  @Test
  void cpfValidoEAceito() {
    assertThat(Documentos.valido("529.982.247-25")).isTrue();
  }

  @Test
  void cpfComDigitoErradoERecusado() {
    assertThat(Documentos.valido("52998224726")).isFalse();
  }

  @ParameterizedTest
  @ValueSource(strings = {"00000000000", "11111111111111", "123", "1234567890123456"})
  void sequenciasIguaisETamanhosErradosSaoRecusados(String documento) {
    assertThat(Documentos.valido(documento)).isFalse();
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "   "})
  void vazioEPermitido(String documento) {
    assertThat(Documentos.valido(documento)).isTrue();
    assertThat(Documentos.valido(null)).isTrue();
  }

  @Test
  void normalizaParaSoDigitos() {
    assertThat(Documentos.normalizar("97.458.533/0001-53")).isEqualTo("97458533000153");
    assertThat(Documentos.normalizar(null)).isEmpty();
  }

  @Test
  void formataCnpjECpf() {
    assertThat(Documentos.formatar("97458533000153")).isEqualTo("97.458.533/0001-53");
    assertThat(Documentos.formatar("52998224725")).isEqualTo("529.982.247-25");
  }

  @Test
  void mascaraCpfNasListas() {
    assertThat(Documentos.mascararCpf("12345678909")).isEqualTo("***.456.789-**");
  }
}
