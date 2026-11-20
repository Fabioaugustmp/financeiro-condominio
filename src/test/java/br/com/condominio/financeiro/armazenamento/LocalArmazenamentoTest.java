package br.com.condominio.financeiro.armazenamento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LocalArmazenamentoTest {

  @TempDir Path pasta;

  private LocalArmazenamento armazenamento() {
    return new LocalArmazenamento(pasta);
  }

  private static byte[] pdf(int tamanho) {
    byte[] c = new byte[tamanho];
    byte[] cabecalho = "%PDF-1.7\n".getBytes(StandardCharsets.US_ASCII);
    System.arraycopy(cabecalho, 0, c, 0, Math.min(cabecalho.length, tamanho));
    return c;
  }

  @Test
  void pdfValidoEGuardadoComHashConferido() throws Exception {
    byte[] conteudo = pdf(2048);

    ArquivoArmazenado guardado =
        armazenamento().salvar(new ArquivoEnviado("nota fiscal.pdf", conteudo));

    String esperado =
        HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(conteudo));
    assertThat(guardado.sha256()).isEqualTo(esperado);
    assertThat(guardado.chave()).isEqualTo(esperado + ".pdf");
    assertThat(guardado.tipo()).isEqualTo("application/pdf");
    assertThat(guardado.tamanho()).isEqualTo(2048);
    assertThat(guardado.nomeOriginal()).isEqualTo("nota fiscal.pdf");
    assertThat(Files.exists(pasta.resolve(guardado.chave()))).isTrue();
    assertThat(armazenamento().abrir(guardado.chave())).isEqualTo(conteudo);
  }

  @Test
  void jpgPngEHeicSaoAceitosPelaAssinatura() {
    byte[] jpg = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3};
    byte[] png = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};
    byte[] heic = {0, 0, 0, 0x18, 'f', 't', 'y', 'p', 'h', 'e', 'i', 'c', 0, 0, 0, 0};

    assertThat(armazenamento().salvar(new ArquivoEnviado("foto.jpg", jpg)).tipo())
        .isEqualTo("image/jpeg");
    assertThat(armazenamento().salvar(new ArquivoEnviado("foto.png", png)).tipo())
        .isEqualTo("image/png");
    assertThat(armazenamento().salvar(new ArquivoEnviado("foto.heic", heic)).tipo())
        .isEqualTo("image/heic");
  }

  @Test
  void tipoProibidoComExtensaoDePdfERecusado() {
    byte[] executavel = "MZ\u0090\u0000programa".getBytes(StandardCharsets.ISO_8859_1);

    assertThatThrownBy(() -> armazenamento().salvar(new ArquivoEnviado("nota.pdf", executavel)))
        .isInstanceOf(ArquivoInvalidoException.class)
        .hasMessage("Tipo de arquivo não aceito. Envie PDF, JPG, PNG ou HEIC.");
  }

  @Test
  void arquivoAcimaDeDezMegabytesERecusado() {
    byte[] grande = pdf((int) LocalArmazenamento.LIMITE_BYTES + 1);

    assertThatThrownBy(() -> armazenamento().salvar(new ArquivoEnviado("grande.pdf", grande)))
        .isInstanceOf(ArquivoInvalidoException.class)
        .hasMessage("O arquivo passa do limite de 10 MB.");
  }

  @Test
  void arquivoNoLimiteExatoEAceito() {
    byte[] limite = pdf((int) LocalArmazenamento.LIMITE_BYTES);

    assertThat(armazenamento().salvar(new ArquivoEnviado("limite.pdf", limite)).tamanho())
        .isEqualTo(LocalArmazenamento.LIMITE_BYTES);
  }

  @Test
  void arquivoVazioERecusado() {
    assertThatThrownBy(() -> armazenamento().salvar(new ArquivoEnviado("vazio.pdf", new byte[0])))
        .isInstanceOf(ArquivoInvalidoException.class);
  }

  @Test
  void nomeComCaminhoETransformadoEmNomeSimples() {
    ArquivoArmazenado guardado =
        armazenamento().salvar(new ArquivoEnviado("..\\..\\etc\\nota.pdf", pdf(64)));

    assertThat(guardado.nomeOriginal()).isEqualTo("nota.pdf");
    assertThat(guardado.chave()).doesNotContain("..").doesNotContain("\\");
  }

  @Test
  void chaveForaDoPadraoNaoEAberta() {
    assertThatThrownBy(() -> armazenamento().abrir("../segredo.txt"))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
