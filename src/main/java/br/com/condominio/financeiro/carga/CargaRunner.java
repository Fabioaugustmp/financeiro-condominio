package br.com.condominio.financeiro.carga;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Perfil {@code carga}: roda os importadores em ordem, grava o resumo no log e encerra a aplicação.
 * Não sobe o servidor web.
 */
@Component
@Profile("carga")
class CargaRunner implements ApplicationRunner {

  private static final Logger LOG = LoggerFactory.getLogger(CargaRunner.class);

  private final List<ImportadorCarga> importadores;
  private final ConfigurableApplicationContext contexto;

  CargaRunner(List<ImportadorCarga> importadores, ConfigurableApplicationContext contexto) {
    this.importadores = importadores;
    this.contexto = contexto;
  }

  @Override
  public void run(ApplicationArguments args) {
    int codigo = 0;
    LOG.info("Carga inicial: {} importador(es).", importadores.size());
    for (ImportadorCarga importador : importadores) {
      ResumoImportacao resumo = importador.importar();
      LOG.info(
          "{}: criados={} ignorados={} erros={}",
          importador.nome(),
          resumo.criados(),
          resumo.ignorados(),
          resumo.erros().size());
      resumo.erros().forEach(erro -> LOG.warn("{}: {}", importador.nome(), erro));
      if (!resumo.erros().isEmpty()) {
        codigo = 1;
      }
    }
    LOG.info("Carga inicial encerrada com código {}.", codigo);
    int codigoSaida = codigo;
    SpringApplication.exit(contexto, () -> codigoSaida);
  }
}
