package br.com.condominio.financeiro.config;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Relógio de todo cálculo de data do sistema. Os testes substituem por uma data fixa. */
@Configuration
public class RelogioConfig {

  public static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");

  @Bean
  Clock clock() {
    return Clock.system(FUSO);
  }
}
