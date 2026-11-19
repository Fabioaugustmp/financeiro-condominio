package br.com.condominio.financeiro;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.LocalDate;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/** Prova que a base de testes sobe um PostgreSQL real, roda o Flyway e usa o relógio fixo. */
class BancoDeIntegracaoTest extends IntegracaoTest {

  @Autowired JdbcTemplate jdbc;
  @Autowired Flyway flyway;
  @Autowired Clock clock;

  @Test
  void sobeOBancoRodaOFlywayEUsaOTempoFixo() {
    Integer um = jdbc.queryForObject("select 1", Integer.class);
    assertThat(um).isEqualTo(1);

    // O Flyway registra o histórico de migrações: a tabela existe mesmo sem migrações ainda.
    Integer historico =
        jdbc.queryForObject("select count(*) from flyway_schema_history", Integer.class);
    assertThat(historico).isNotNull();
    assertThat(flyway.info().pending()).isEmpty();

    assertThat(LocalDate.now(clock)).isEqualTo(LocalDate.of(2026, 11, 16));
  }
}
