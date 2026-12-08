package br.com.condominio.financeiro.extrato;

import br.com.condominio.financeiro.cadastro.conta.Conta;
import br.com.condominio.financeiro.usuario.Usuario;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/** Registro de cada arquivo OFX importado, preservando arquivo original e saldo final (FIN-050). */
@Entity
@Table(name = "importacao_extrato")
public class ImportacaoExtrato {

  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "importacao_extrato_seq")
  @SequenceGenerator(
      name = "importacao_extrato_seq",
      sequenceName = "importacao_extrato_seq",
      allocationSize = 50)
  private Long id;

  @ManyToOne(optional = false)
  @JoinColumn(name = "conta_id", nullable = false)
  private Conta conta;

  @Column(name = "arquivo_nome", nullable = false, length = 255)
  private String arquivoNome;

  @Column(name = "arquivo_chave", nullable = false, length = 120)
  private String arquivoChave;

  @Column(nullable = false, length = 64)
  private String sha256;

  @Column(name = "acct_id", length = 80)
  private String acctId;

  @Column(name = "data_inicio")
  private LocalDate dataInicio;

  @Column(name = "data_fim")
  private LocalDate dataFim;

  @Column(name = "saldo_final", precision = 14, scale = 2)
  private BigDecimal saldoFinal;

  @Column(name = "data_saldo_final")
  private LocalDate dataSaldoFinal;

  @Column(name = "total_lancamentos", nullable = false)
  private int totalLancamentos;

  @Column(name = "novos_lancamentos", nullable = false)
  private int novosLancamentos;

  @Column(name = "importado_em", nullable = false)
  private OffsetDateTime importadoEm;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "importado_por_id")
  private Usuario importadoPor;

  protected ImportacaoExtrato() {
    // exigido pelo JPA
  }

  public static ImportacaoExtrato registrar(
      Conta conta,
      String arquivoNome,
      String arquivoChave,
      String sha256,
      OfxExtrato ofx,
      int novosLancamentos,
      OffsetDateTime importadoEm,
      Usuario importadoPor) {
    ImportacaoExtrato imp = new ImportacaoExtrato();
    imp.conta = conta;
    imp.arquivoNome = arquivoNome;
    imp.arquivoChave = arquivoChave;
    imp.sha256 = sha256;
    imp.acctId = ofx.acctId() == null || ofx.acctId().isBlank() ? null : ofx.acctId().trim();
    imp.dataInicio = ofx.dataInicio();
    imp.dataFim = ofx.dataFim();
    imp.saldoFinal =
        ofx.saldoFinal() == null ? null : ofx.saldoFinal().setScale(2, RoundingMode.HALF_EVEN);
    imp.dataSaldoFinal = ofx.dataSaldoFinal();
    imp.totalLancamentos = ofx.transacoes().size();
    imp.novosLancamentos = novosLancamentos;
    imp.importadoEm = importadoEm;
    imp.importadoPor = importadoPor;
    return imp;
  }

  public Long getId() {
    return id;
  }

  public Conta getConta() {
    return conta;
  }

  public String getArquivoNome() {
    return arquivoNome;
  }

  public String getArquivoChave() {
    return arquivoChave;
  }

  public String getSha256() {
    return sha256;
  }

  public String getAcctId() {
    return acctId;
  }

  public LocalDate getDataInicio() {
    return dataInicio;
  }

  public LocalDate getDataFim() {
    return dataFim;
  }

  public BigDecimal getSaldoFinal() {
    return saldoFinal;
  }

  public LocalDate getDataSaldoFinal() {
    return dataSaldoFinal;
  }

  public int getTotalLancamentos() {
    return totalLancamentos;
  }

  public int getNovosLancamentos() {
    return novosLancamentos;
  }

  public OffsetDateTime getImportadoEm() {
    return importadoEm;
  }

  public Usuario getImportadoPor() {
    return importadoPor;
  }
}
