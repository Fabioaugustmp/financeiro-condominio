package br.com.condominio.financeiro;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Base dos testes de integração: PostgreSQL real via Testcontainers, perfil {@code test} e relógio
 * fixo. O Flyway roda na subida do contexto, como em produção.
 *
 * <p>O contêiner é único para toda a execução e sobe uma vez, no bloco estático. Não usamos
 * {@code @Container}: ele para ao fim de cada classe de teste, e o contexto Spring em cache
 * continuaria apontando para a porta de um contêiner parado.
 *
 * <p>Os testes rodam no contêiner {@code ferramentas} (ver compose.yaml), que usa o Docker do host
 * pelo socket montado.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(RelogioFixoTestConfig.class)
public abstract class IntegracaoTest {

  @ServiceConnection
  static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer(DockerImageName.parse("postgres:16.16"));

  static {
    POSTGRES.start();
  }

  public static PostgreSQLContainer postgres() {
    return POSTGRES;
  }
}
