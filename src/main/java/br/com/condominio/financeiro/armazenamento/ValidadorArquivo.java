package br.com.condominio.financeiro.armazenamento;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.regex.Pattern;

/** Validações compartilhadas entre armazenamento local e S3-compatível (FIN-018, FIN-069). */
final class ValidadorArquivo {

  static final long LIMITE_BYTES = 10L * 1024 * 1024;
  private static final Pattern CHAVE_VALIDA = Pattern.compile("[0-9a-f]{64}\\.(pdf|jpg|png|heic)");

  private ValidadorArquivo() {}

  static ArquivoArmazenado validarEPreparar(ArquivoEnviado arquivo) {
    byte[] conteudo = arquivo.conteudo();
    if (conteudo == null || conteudo.length == 0) {
      throw new ArquivoInvalidoException("O arquivo está vazio.");
    }
    if (conteudo.length > LIMITE_BYTES) {
      throw new ArquivoInvalidoException("O arquivo passa do limite de 10 MB.");
    }
    TipoArquivo tipo =
        TipoArquivo.detectar(conteudo)
            .orElseThrow(() ->
                new ArquivoInvalidoException(
                    "Tipo de arquivo não aceito. Envie PDF, JPG, PNG ou HEIC."));

    String sha256 = sha256(conteudo);
    String chave = sha256 + "." + tipo.extensao();
    return new ArquivoArmazenado(
        chave, nomeSeguro(arquivo.nomeOriginal()), tipo.mime(), conteudo.length, sha256);
  }

  static void validarChave(String chave) {
    if (chave == null || !CHAVE_VALIDA.matcher(chave).matches()) {
      throw new IllegalArgumentException("Chave de arquivo inválida.");
    }
  }

  static void validarValidade(Duration validade) {
    if (validade == null || validade.isNegative() || validade.isZero()) {
      throw new IllegalArgumentException("A validade da URL assinada deve ser positiva.");
    }
  }

  static String sha256(byte[] conteudo) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(conteudo));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 indisponível na JVM.", e);
    }
  }

  private static String nomeSeguro(String nome) {
    if (nome == null || nome.isBlank()) {
      return "arquivo";
    }
    String base = nome.replace('\\', '/');
    base = base.substring(base.lastIndexOf('/') + 1);
    return base.replaceAll("[\\p{Cntrl}]", "").trim();
  }
}
