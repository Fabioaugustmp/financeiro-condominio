package br.com.condominio.financeiro.comum;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.condominio.financeiro.IntegracaoTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;

/**
 * O application.properties é lido em ISO-8859-1. Um acento gravado direto em UTF-8 aparecia como
 * "CondomÃ­nio" no cabeçalho de todas as telas.
 */
class NomeCondominioTest extends IntegracaoTest {

  @Autowired Environment ambiente;

  @Test
  void nomePadraoDoCondominioSaiComAcentoCorreto() {
    assertThat(ambiente.getProperty("condominio.nome")).isEqualTo("Condomínio");
  }
}
