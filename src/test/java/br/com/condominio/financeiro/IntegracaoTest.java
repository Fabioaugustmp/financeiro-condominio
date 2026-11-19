package br.com.condominio.financeiro;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Base dos testes de integração: PostgreSQL real via Testcontainers, perfil {@code test} e relógio
 * fixo. O Flyway roda na subida do contexto, como em produção.
 *
 * <p>Os testes rodam no contêiner {@code ferramentas} (ver compose.yaml), que usa o Docker do host
 * pelo socket montado.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(RelogioFixoTestConfig.class)
@Testcontainers
abstract class IntegracaoTest {

  @Container @ServiceConnection
  static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer(DockerImageName.parse("postgres:16.16"));
}
