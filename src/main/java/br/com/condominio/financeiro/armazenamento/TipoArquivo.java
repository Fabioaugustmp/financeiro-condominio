package br.com.condominio.financeiro.armazenamento;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Optional;

/**
 * Tipos aceitos, reconhecidos pela assinatura do conteúdo (não pela extensão, que o usuário
 * escolhe): PDF, JPG, PNG e HEIC.
 */
enum TipoArquivo {
  PDF("pdf", "application/pdf"),
  JPG("jpg", "image/jpeg"),
  PNG("png", "image/png"),
  HEIC("heic", "image/heic");

  private final String extensao;
  private final String mime;

  TipoArquivo(String extensao, String mime) {
    this.extensao = extensao;
    this.mime = mime;
  }

  String extensao() {
    return extensao;
  }

  String mime() {
    return mime;
  }

  static Optional<TipoArquivo> detectar(byte[] c) {
    if (comeca(c, "%PDF".getBytes(StandardCharsets.US_ASCII))) {
      return Optional.of(PDF);
    }
    if (comeca(c, new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF})) {
      return Optional.of(JPG);
    }
    if (comeca(c, new byte[] {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A})) {
      return Optional.of(PNG);
    }
    if (ehHeic(c)) {
      return Optional.of(HEIC);
    }
    return Optional.empty();
  }

  /** Contêiner ISO-BMFF: "ftyp" no offset 4 e uma marca de imagem HEIF no offset 8. */
  private static boolean ehHeic(byte[] c) {
    if (c.length < 12
        || !comeca(Arrays.copyOfRange(c, 4, 8), "ftyp".getBytes(StandardCharsets.US_ASCII))) {
      return false;
    }
    String marca = new String(c, 8, 4, StandardCharsets.US_ASCII);
    return switch (marca) {
      case "heic", "heix", "mif1", "msf1", "heim", "heis" -> true;
      default -> false;
    };
  }

  private static boolean comeca(byte[] conteudo, byte[] prefixo) {
    if (conteudo.length < prefixo.length) {
      return false;
    }
    return Arrays.equals(Arrays.copyOf(conteudo, prefixo.length), prefixo);
  }
}
