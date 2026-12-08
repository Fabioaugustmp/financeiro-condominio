package br.com.condominio.financeiro.extrato;

import br.com.condominio.financeiro.comum.CampoInvalidoException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Guarda o arquivo OFX original em subpasta privada do servidor, fora do repositório (FIN-050). */
@Component
public class ArmazenamentoExtrato {

  private static final long LIMITE_BYTES = 10L * 1024 * 1024;

  private final Path pastaExtratos;

  public ArmazenamentoExtrato(@Value("${armazenamento.pasta}") String pastaBase) {
    this.pastaExtratos = Path.of(pastaBase, "extratos");
  }

  public ArquivoOfxGuardado salvar(String nomeOriginal, byte[] conteudo) {
    if (conteudo == null || conteudo.length == 0) {
      throw new CampoInvalidoException("arquivo", "Envie um arquivo OFX não vazio.");
    }
    if (conteudo.length > LIMITE_BYTES) {
      throw new CampoInvalidoException("arquivo", "O arquivo OFX passa do limite de 10 MB.");
    }
    String sha256 = sha256(conteudo);
    String chave = sha256 + ".ofx";
    try {
      Files.createDirectories(pastaExtratos);
      Files.write(pastaExtratos.resolve(chave), conteudo);
    } catch (IOException e) {
      throw new UncheckedIOException("Não foi possível guardar o arquivo OFX.", e);
    }
    return new ArquivoOfxGuardado(chave, nomeSeguro(nomeOriginal), sha256);
  }

  public Path resolver(String chave) {
    return pastaExtratos.resolve(chave);
  }

  private static String sha256(byte[] conteudo) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(conteudo));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 indisponível na JVM.", e);
    }
  }

  private static String nomeSeguro(String nome) {
    if (nome == null || nome.isBlank()) {
      return "extrato.ofx";
    }
    String base = nome.replace('\\', '/');
    base = base.substring(base.lastIndexOf('/') + 1);
    return base.replaceAll("[\\p{Cntrl}]", "").trim();
  }

  public record ArquivoOfxGuardado(String chave, String nomeOriginal, String sha256) {}
}
