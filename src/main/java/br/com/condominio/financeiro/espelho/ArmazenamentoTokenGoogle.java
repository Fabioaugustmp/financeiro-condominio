package br.com.condominio.financeiro.espelho;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Grava e lê o refresh token OAuth do Google no arquivo configurado em {@code ESPELHO_TOKEN_PATH},
 * fora do repositório (FIN-081). Nunca guarda client_secret no arquivo.
 */
public class ArmazenamentoTokenGoogle {

  private static final Pattern CAMPO_REFRESH =
      Pattern.compile("\"refresh_token\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"");

  private final Path caminho;

  public ArmazenamentoTokenGoogle(Path caminho) {
    this.caminho = caminho;
  }

  public void salvarRefreshToken(String refreshToken) {
    if (refreshToken == null || refreshToken.isBlank()) {
      throw new ErroEspelhoException("Refresh token vazio retornado pelo Google.");
    }
    try {
      Path pai = caminho.toAbsolutePath().getParent();
      if (pai != null) {
        Files.createDirectories(pai);
      }
      String json =
          "{\n"
              + "  \"refresh_token\": \""
              + escaparJson(refreshToken.trim())
              + "\",\n"
              + "  \"atualizado_em\": \""
              + Instant.now()
              + "\"\n"
              + "}\n";
      Files.writeString(caminho, json, StandardCharsets.UTF_8);
      restringirPermissoesPosix();
    } catch (IOException e) {
      throw new ErroEspelhoException(
          "Não foi possível gravar o token do Google em " + caminho + ".", e);
    }
  }

  public Optional<String> lerRefreshToken() {
    if (!Files.exists(caminho)) {
      return Optional.empty();
    }
    try {
      String conteudo = Files.readString(caminho, StandardCharsets.UTF_8);
      Matcher m = CAMPO_REFRESH.matcher(conteudo);
      if (!m.find()) {
        return Optional.empty();
      }
      String token = desescaparJson(m.group(1));
      return token.isBlank() ? Optional.empty() : Optional.of(token);
    } catch (IOException e) {
      throw new ErroEspelhoException(
          "Não foi possível ler o token do Google em " + caminho + ".", e);
    }
  }

  public Path caminho() {
    return caminho;
  }

  private void restringirPermissoesPosix() {
    try {
      Files.setPosixFilePermissions(
          caminho, EnumSet.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE));
    } catch (UnsupportedOperationException | IOException ignorado) {
      // Sistemas sem POSIX (ex.: Windows) ignoram.
    }
  }

  private static String escaparJson(String texto) {
    return texto.replace("\\", "\\\\").replace("\"", "\\\"");
  }

  private static String desescaparJson(String texto) {
    return texto.replace("\\\"", "\"").replace("\\\\", "\\");
  }
}
