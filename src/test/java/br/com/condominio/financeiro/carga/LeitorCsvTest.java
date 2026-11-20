package br.com.condominio.financeiro.carga;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LeitorCsvTest {

  @TempDir Path pasta;

  @Test
  void lêCamposComVirgulaEAspasEscapadas() throws Exception {
    Path arquivo = pasta.resolve("t.csv");
    Files.writeString(
        arquivo,
        "Nome,Obs\n\"Mão de obra, terceirizada\",\"diz \"\"oi\"\"\"\nOutro,simples\n",
        StandardCharsets.UTF_8);

    var linhas = LeitorCsv.ler(arquivo);

    assertThat(linhas).hasSize(2);
    assertThat(linhas.get(0).get("Nome")).isEqualTo("Mão de obra, terceirizada");
    assertThat(linhas.get(0).get("Obs")).isEqualTo("diz \"oi\"");
    assertThat(linhas.get(1).numero()).isEqualTo(3);
  }

  @Test
  void ignoraBomEQuebrasDeLinhaDoWindows() {
    var linhas = LeitorCsv.ler("﻿A,B\r\n1,2\r\n3,4\r\n");

    assertThat(linhas).hasSize(2);
    assertThat(linhas.get(0).get("A")).isEqualTo("1");
  }

  @Test
  void linhaComNumeroDeCamposErradoEhErroComANumeracao() {
    assertThatThrownBy(() -> LeitorCsv.ler("A,B\n1,2\n3\n"))
        .isInstanceOf(CsvInvalidoException.class)
        .hasMessageContaining("Linha 3");
  }

  @Test
  void aspasSemFechamentoEhErro() {
    assertThatThrownBy(() -> LeitorCsv.ler("A,B\n\"sem fim,2\n"))
        .isInstanceOf(CsvInvalidoException.class);
  }

  @Test
  void categoriasDaPlanilhaTemVinteENoveLinhas() {
    Path arquivo = Path.of("dados", "categorias.csv");
    assumeTrue(Files.exists(arquivo), "dados/ não está no disco (ele fica fora do Git).");

    assertThat(LeitorCsv.ler(arquivo)).hasSize(29);
  }
}
