package br.com.condominio.financeiro.armazenamento;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.util.HexFormat;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Armazenamento em uma pasta do servidor, fora do repositório (perfil local e testes). */
@Component
public class LocalArmazenamento implements ArmazenamentoArquivos {

  /** Limite por arquivo: 10 MB. */
  static final long LIMITE_BYTES = 10L * 1024 * 1024;

  private static final Pattern CHAVE_VALIDA = Pattern.compile("[0-9a-f]{64}\\.(pdf|jpg|png|heic)");

  private final Path pasta;
  private final AssinadorUrlArquivo assinador;
  private final Clock clock;

  @Autowired
  public LocalArmazenamento(
      @Value("${armazenamento.pasta}") String pasta, AssinadorUrlArquivo assinador, Clock clock) {
    this(Path.of(pasta), assinador, clock);
  }

  public LocalArmazenamento(Path pasta) {
    this(pasta, new AssinadorUrlArquivo(""), Clock.systemUTC());
  }

  public LocalArmazenamento(Path pasta, AssinadorUrlArquivo assinador, Clock clock) {
    this.pasta = pasta;
    this.assinador = assinador;
    this.clock = clock;
  }

  @Override
  public ArquivoArmazenado salvar(ArquivoEnviado arquivo) {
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
    gravar(chave, conteudo);
    return new ArquivoArmazenado(
        chave, nomeSeguro(arquivo.nomeOriginal()), tipo.mime(), conteudo.length, sha256);
  }

  @Override
  public byte[] abrir(String chave) {
    validarChave(chave);
    try {
      return Files.readAllBytes(pasta.resolve(chave));
    } catch (IOException e) {
      throw new UncheckedIOException("Não foi possível ler o arquivo.", e);
    }
  }

  @Override
  public String urlAssinada(String chave, Duration validade) {
    validarChave(chave);
    if (validade == null || validade.isNegative() || validade.isZero()) {
      throw new IllegalArgumentException("A validade da URL assinada deve ser positiva.");
    }
    long exp = clock.instant().plus(validade).getEpochSecond();
    String sig = assinador.assinar(chave, exp);
    return "/transparencia/comprovantes/arquivo?chave=" + chave + "&exp=" + exp + "&sig=" + sig;
  }

  private static void validarChave(String chave) {
    if (chave == null || !CHAVE_VALIDA.matcher(chave).matches()) {
      throw new IllegalArgumentException("Chave de arquivo inválida.");
    }
  }

  private void gravar(String chave, byte[] conteudo) {
    try {
      Files.createDirectories(pasta);
      Files.write(pasta.resolve(chave), conteudo);
    } catch (IOException e) {
      throw new UncheckedIOException("Não foi possível guardar o arquivo.", e);
    }
  }

  static String sha256(byte[] conteudo) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(conteudo));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 indisponível na JVM.", e);
    }
  }

  /** Só o nome, sem caminho, e sem caracteres que causem problema em tela. */
  private static String nomeSeguro(String nome) {
    if (nome == null || nome.isBlank()) {
      return "arquivo";
    }
    String base = nome.replace('\\', '/');
    base = base.substring(base.lastIndexOf('/') + 1);
    return base.replaceAll("[\\p{Cntrl}]", "").trim();
  }
}
