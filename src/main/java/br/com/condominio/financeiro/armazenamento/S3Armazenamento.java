package br.com.condominio.financeiro.armazenamento;

import java.time.Duration;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

/**
 * Implementação S3-compatível de {@link ArmazenamentoArquivos} para produção (AWS S3, Cloudflare
 * R2, MinIO, Backblaze B2) (FIN-069).
 */
public class S3Armazenamento implements ArmazenamentoArquivos {

  private final S3Client s3Client;
  private final S3Presigner s3Presigner;
  private final String bucket;
  private final String prefixo;

  public S3Armazenamento(
      S3Client s3Client, S3Presigner s3Presigner, String bucket, String prefixo) {
    if (bucket == null || bucket.isBlank()) {
      throw new IllegalArgumentException("O nome do bucket S3 é obrigatório.");
    }
    this.s3Client = s3Client;
    this.s3Presigner = s3Presigner;
    this.bucket = bucket.trim();
    this.prefixo = normalizarPrefixo(prefixo);
  }

  @Override
  public ArquivoArmazenado salvar(ArquivoEnviado arquivo) {
    ArquivoArmazenado metadados = ValidadorArquivo.validarEPreparar(arquivo);
    String objeto = chaveObjeto(metadados.chave());
    PutObjectRequest req =
        PutObjectRequest.builder()
            .bucket(bucket)
            .key(objeto)
            .contentType(metadados.tipo())
            .contentLength(metadados.tamanho())
            .build();
    s3Client.putObject(req, RequestBody.fromBytes(arquivo.conteudo()));
    return metadados;
  }

  @Override
  public byte[] abrir(String chave) {
    ValidadorArquivo.validarChave(chave);
    GetObjectRequest req =
        GetObjectRequest.builder().bucket(bucket).key(chaveObjeto(chave)).build();
    return s3Client.getObjectAsBytes(req).asByteArray();
  }

  @Override
  public String urlAssinada(String chave, Duration validade) {
    ValidadorArquivo.validarChave(chave);
    ValidadorArquivo.validarValidade(validade);
    GetObjectRequest getReq =
        GetObjectRequest.builder().bucket(bucket).key(chaveObjeto(chave)).build();
    GetObjectPresignRequest presignReq =
        GetObjectPresignRequest.builder()
            .signatureDuration(validade)
            .getObjectRequest(getReq)
            .build();
    return s3Presigner.presignGetObject(presignReq).url().toString();
  }

  private String chaveObjeto(String chave) {
    return prefixo.isEmpty() ? chave : prefixo + chave;
  }

  private static String normalizarPrefixo(String prefixo) {
    if (prefixo == null || prefixo.isBlank()) {
      return "";
    }
    String limpo = prefixo.trim();
    while (limpo.startsWith("/")) {
      limpo = limpo.substring(1);
    }
    return limpo.endsWith("/") ? limpo : limpo + "/";
  }
}
