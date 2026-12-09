package br.com.condominio.financeiro.armazenamento;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Armazenamento em uma pasta do servidor, fora do repositório (perfil local e testes). */
@Component
@ConditionalOnProperty(name = "armazenamento.tipo", havingValue = "local", matchIfMissing = true)
public class LocalArmazenamento implements ArmazenamentoArquivos {

  /** Limite por arquivo: 10 MB. */
  static final long LIMITE_BYTES = ValidadorArquivo.LIMITE_BYTES;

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
    ArquivoArmazenado metadados = ValidadorArquivo.validarEPreparar(arquivo);
    gravar(metadados.chave(), arquivo.conteudo());
    return metadados;
  }

  @Override
  public byte[] abrir(String chave) {
    ValidadorArquivo.validarChave(chave);
    try {
      return Files.readAllBytes(pasta.resolve(chave));
    } catch (IOException e) {
      throw new UncheckedIOException("Não foi possível ler o arquivo.", e);
    }
  }

  @Override
  public String urlAssinada(String chave, Duration validade) {
    ValidadorArquivo.validarChave(chave);
    ValidadorArquivo.validarValidade(validade);
    long exp = clock.instant().plus(validade).getEpochSecond();
    String sig = assinador.assinar(chave, exp);
    return "/transparencia/comprovantes/arquivo?chave=" + chave + "&exp=" + exp + "&sig=" + sig;
  }

  private void gravar(String chave, byte[] conteudo) {
    try {
      Files.createDirectories(pasta);
      Files.write(pasta.resolve(chave), conteudo);
    } catch (IOException e) {
      throw new UncheckedIOException("Não foi possível guardar o arquivo.", e);
    }
  }
}
