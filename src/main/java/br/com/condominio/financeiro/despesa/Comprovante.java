package br.com.condominio.financeiro.despesa;

import br.com.condominio.financeiro.armazenamento.ArquivoArmazenado;
import br.com.condominio.financeiro.comum.BaseEntity;
import br.com.condominio.financeiro.entrada.Entrada;
import br.com.condominio.financeiro.entrada.TransferenciaInterna;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import org.hibernate.envers.Audited;

/**
 * Comprovante ligado a uma despesa (ou, na fase 4, a uma entrada). Pode ser um arquivo guardado no
 * armazenamento privado (com SHA-256) ou uma {@code urlExterna} vinda da migração do Google Drive.
 */
@Entity
@Table(name = "comprovante")
@Audited
public class Comprovante extends BaseEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "comprovante_seq")
  @SequenceGenerator(
      name = "comprovante_seq",
      sequenceName = "comprovante_seq",
      allocationSize = 50)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "despesa_id")
  private Despesa despesa;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "entrada_id")
  private Entrada entrada;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "transferencia_id")
  private TransferenciaInterna transferencia;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 30)
  private TipoComprovante tipo;

  @Column(name = "arquivo_chave", length = 100)
  private String arquivoChave;

  @Column(name = "arquivo_nome", length = 255)
  private String arquivoNome;

  @Column(name = "arquivo_tipo", length = 100)
  private String arquivoTipo;

  @Column(name = "arquivo_tamanho")
  private Long arquivoTamanho;

  @Column(length = 64)
  private String sha256;

  @Column(name = "url_externa", columnDefinition = "text")
  private String urlExterna;

  @Column(name = "url_drive_espelho", columnDefinition = "text")
  private String urlDriveEspelho;

  protected Comprovante() {
    // exigido pelo JPA
  }

  public static Comprovante deArquivo(
      Despesa despesa, TipoComprovante tipo, ArquivoArmazenado arquivo) {
    Comprovante c = new Comprovante();
    c.despesa = despesa;
    c.tipo = tipo;
    c.arquivoChave = arquivo.chave();
    c.arquivoNome = arquivo.nomeOriginal();
    c.arquivoTipo = arquivo.tipo();
    c.arquivoTamanho = arquivo.tamanho();
    c.sha256 = arquivo.sha256();
    return c;
  }

  public static Comprovante deArquivoEntrada(
      Entrada entrada, TipoComprovante tipo, ArquivoArmazenado arquivo) {
    Comprovante c = new Comprovante();
    c.entrada = entrada;
    c.tipo = tipo;
    c.arquivoChave = arquivo.chave();
    c.arquivoNome = arquivo.nomeOriginal();
    c.arquivoTipo = arquivo.tipo();
    c.arquivoTamanho = arquivo.tamanho();
    c.sha256 = arquivo.sha256();
    return c;
  }

  public static Comprovante deArquivoTransferencia(
      TransferenciaInterna transferencia, TipoComprovante tipo, ArquivoArmazenado arquivo) {
    Comprovante c = new Comprovante();
    c.transferencia = transferencia;
    c.tipo = tipo;
    c.arquivoChave = arquivo.chave();
    c.arquivoNome = arquivo.nomeOriginal();
    c.arquivoTipo = arquivo.tipo();
    c.arquivoTamanho = arquivo.tamanho();
    c.sha256 = arquivo.sha256();
    return c;
  }

  public static Comprovante deUrlExterna(Despesa despesa, TipoComprovante tipo, String urlExterna) {
    Comprovante c = new Comprovante();
    c.despesa = despesa;
    c.tipo = tipo;
    c.urlExterna = urlExterna.trim();
    return c;
  }

  public void registrarUrlDriveEspelho(String urlDriveEspelho) {
    this.urlDriveEspelho =
        urlDriveEspelho == null || urlDriveEspelho.isBlank() ? null : urlDriveEspelho.trim();
  }

  /**
   * Reassocia o comprovante da linha migrada temporária para a transferência convertida (FIN-048).
   */
  public void moverParaTransferencia(TransferenciaInterna transferencia) {
    this.despesa = null;
    this.transferencia = transferencia;
  }

  public Long getId() {
    return id;
  }

  public Despesa getDespesa() {
    return despesa;
  }

  public Entrada getEntrada() {
    return entrada;
  }

  public TransferenciaInterna getTransferencia() {
    return transferencia;
  }

  public TipoComprovante getTipo() {
    return tipo;
  }

  public String getArquivoChave() {
    return arquivoChave;
  }

  public String getArquivoNome() {
    return arquivoNome;
  }

  public String getArquivoTipo() {
    return arquivoTipo;
  }

  public Long getArquivoTamanho() {
    return arquivoTamanho;
  }

  public String getSha256() {
    return sha256;
  }

  public String getUrlExterna() {
    return urlExterna;
  }

  public String getUrlDriveEspelho() {
    return urlDriveEspelho;
  }
}
