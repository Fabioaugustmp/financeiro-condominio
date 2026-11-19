package br.com.condominio.financeiro;

import static br.com.condominio.financeiro.config.RelogioConfig.FUSO;

import java.time.Clock;
import java.time.Instant;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** Data fixa de referência dos testes: 16/11/2026, meio-dia em São Paulo. */
@TestConfiguration(proxyBeanMethods = false)
public class RelogioFixoTestConfig {

  public static final Instant DATA_FIXA = Instant.parse("2026-11-16T15:00:00Z");

  // Nome próprio: o bean de produção se chama "clock" e o Boot não permite sobrescrita de nome.
  @Bean
  @Primary
  Clock relogioFixo() {
    return Clock.fixed(DATA_FIXA, FUSO);
  }
}
