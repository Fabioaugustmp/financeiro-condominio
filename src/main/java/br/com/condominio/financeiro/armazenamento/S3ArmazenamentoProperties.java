package br.com.condominio.financeiro.armazenamento;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Configurações do armazenamento S3-compatível para produção (FIN-069). */
@ConfigurationProperties(prefix = "armazenamento.s3")
public class S3ArmazenamentoProperties {

  private String endpoint;
  private String regiao = "us-east-1";
  private String bucket;
  private String accessKey;
  private String secretKey;
  private boolean pathStyle = true;
  private String prefixo = "";

  public String getEndpoint() {
    return endpoint;
  }

  public void setEndpoint(String endpoint) {
    this.endpoint = endpoint;
  }

  public String getRegiao() {
    return regiao;
  }

  public void setRegiao(String regiao) {
    this.regiao = regiao;
  }

  public String getBucket() {
    return bucket;
  }

  public void setBucket(String bucket) {
    this.bucket = bucket;
  }

  public String getAccessKey() {
    return accessKey;
  }

  public void setAccessKey(String accessKey) {
    this.accessKey = accessKey;
  }

  public String getSecretKey() {
    return secretKey;
  }

  public void setSecretKey(String secretKey) {
    this.secretKey = secretKey;
  }

  public boolean isPathStyle() {
    return pathStyle;
  }

  public void setPathStyle(boolean pathStyle) {
    this.pathStyle = pathStyle;
  }

  public String getPrefixo() {
    return prefixo;
  }

  public void setPrefixo(String prefixo) {
    this.prefixo = prefixo == null ? "" : prefixo;
  }
}
