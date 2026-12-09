package br.com.condominio.financeiro.armazenamento;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Gera e valida assinaturas HMAC-SHA256 com validade curta para URLs públicas de comprovantes
 * (FIN-078). A comparação usa {@link MessageDigest#isEqual} (tempo constante).
 */
@Component
public class AssinadorUrlArquivo {

  private static final String ALGORITMO = "HmacSHA256";

  public enum ResultadoValidacao {
    VALIDA,
    EXPIRADA,
    ADULTERADA
  }

  private final byte[] segredo;

  @Autowired
  public AssinadorUrlArquivo(@Value("${seguranca.url-assinada.segredo:}") String segredoConfig) {
    if (segredoConfig != null && !segredoConfig.isBlank()) {
      this.segredo = segredoConfig.trim().getBytes(StandardCharsets.UTF_8);
    } else {
      byte[] aleatorio = new byte[32];
      new SecureRandom().nextBytes(aleatorio);
      this.segredo = aleatorio;
    }
  }

  public AssinadorUrlArquivo(byte[] segredo) {
    this.segredo = segredo.clone();
  }

  public String assinar(String chave, long expiraEmEpochSegundos) {
    String carga = chave + "|" + expiraEmEpochSegundos;
    try {
      Mac mac = Mac.getInstance(ALGORITMO);
      mac.init(new SecretKeySpec(segredo, ALGORITMO));
      byte[] digest = mac.doFinal(carga.getBytes(StandardCharsets.UTF_8));
      return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("Falha ao assinar URL de comprovante.", e);
    }
  }

  public ResultadoValidacao validar(
      String chave, long expiraEmEpochSegundos, String assinatura, Instant agora) {
    if (chave == null || chave.isBlank() || assinatura == null || assinatura.isBlank()) {
      return ResultadoValidacao.ADULTERADA;
    }
    String esperada = assinar(chave, expiraEmEpochSegundos);
    boolean igual =
        MessageDigest.isEqual(
            esperada.getBytes(StandardCharsets.UTF_8), assinatura.getBytes(StandardCharsets.UTF_8));
    if (!igual) {
      return ResultadoValidacao.ADULTERADA;
    }
    if (expiraEmEpochSegundos < agora.getEpochSecond()) {
      return ResultadoValidacao.EXPIRADA;
    }
    return ResultadoValidacao.VALIDA;
  }
}
