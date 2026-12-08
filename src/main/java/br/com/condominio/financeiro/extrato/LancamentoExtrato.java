package br.com.condominio.financeiro.extrato;

import br.com.condominio.financeiro.cadastro.conta.Conta;
import br.com.condominio.financeiro.comum.BaseEntity;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.entrada.Entrada;
import br.com.condominio.financeiro.entrada.TransferenciaInterna;
import br.com.condominio.financeiro.usuario.Usuario;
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
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import org.hibernate.envers.Audited;
import org.hibernate.envers.RelationTargetAuditMode;

/**
 * Lançamento importado de um extrato OFX bancário (FIN-050). Único por {@code conta + fitid}. Valor
 * negativo representa saída e positivo representa entrada.
 */
@Entity
@Table(name = "lancamento_extrato")
@Audited
public class LancamentoExtrato extends BaseEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "lancamento_extrato_seq")
  @SequenceGenerator(
      name = "lancamento_extrato_seq",
      sequenceName = "lancamento_extrato_seq",
      allocationSize = 50)
  private Long id;

  @ManyToOne(optional = false)
  @JoinColumn(name = "conta_id", nullable = false)
  private Conta conta;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "importacao_id", nullable = false)
  @Audited(targetAuditMode = RelationTargetAuditMode.NOT_AUDITED)
  private ImportacaoExtrato importacao;

  @Column(nullable = false, length = 120)
  private String fitid;

  @Column(nullable = false)
  private LocalDate data;

  @Column(nullable = false, precision = 14, scale = 2)
  private BigDecimal valor;

  @Column(nullable = false, length = 500)
  private String memo;

  @Column(name = "arquivo_origem", nullable = false, length = 255)
  private String arquivoOrigem;

  @Column(name = "importado_em", nullable = false)
  private OffsetDateTime importadoEm;

  @Enumerated(EnumType.STRING)
  @Column(name = "status_conciliacao", nullable = false, length = 30)
  private StatusConciliacao statusConciliacao;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "despesa_id")
  private Despesa despesa;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "entrada_id")
  private Entrada entrada;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "transferencia_id")
  private TransferenciaInterna transferencia;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "conciliado_por_id")
  private Usuario conciliadoPor;

  @Enumerated(EnumType.STRING)
  @Column(length = 20)
  private MetodoConciliacao metodo;

  @Column(name = "motivo_manual", columnDefinition = "text")
  private String motivoManual;

  protected LancamentoExtrato() {
    // exigido pelo JPA
  }

  public static LancamentoExtrato novo(
      Conta conta,
      ImportacaoExtrato importacao,
      OfxTransacao transacao,
      String arquivoOrigem,
      OffsetDateTime importadoEm) {
    LancamentoExtrato l = new LancamentoExtrato();
    l.conta = conta;
    l.importacao = importacao;
    l.fitid = transacao.fitid().trim();
    l.data = transacao.data();
    l.valor = transacao.valor().setScale(2, RoundingMode.HALF_EVEN);
    String desc = transacao.descricaoCombinada();
    l.memo = desc.isEmpty() ? "(Sem descrição)" : truncar(desc, 500);
    l.arquivoOrigem = arquivoOrigem;
    l.importadoEm = importadoEm;
    l.statusConciliacao = StatusConciliacao.PENDENTE;
    return l;
  }

  public boolean isSaida() {
    return valor.signum() < 0;
  }

  public boolean isEntrada() {
    return valor.signum() > 0;
  }

  public BigDecimal valorAbsoluto() {
    return valor.abs().setScale(2, RoundingMode.HALF_EVEN);
  }

  public void conciliarComDespesa(
      Despesa despesa, MetodoConciliacao metodo, Usuario autor, String motivoManual) {
    limparVinculos();
    this.despesa = despesa;
    this.statusConciliacao = StatusConciliacao.CONCILIADO;
    this.metodo = metodo;
    this.conciliadoPor = autor;
    this.motivoManual = normalizarOpcional(motivoManual);
  }

  public void conciliarComEntrada(
      Entrada entrada, MetodoConciliacao metodo, Usuario autor, String motivoManual) {
    limparVinculos();
    this.entrada = entrada;
    this.statusConciliacao = StatusConciliacao.CONCILIADO;
    this.metodo = metodo;
    this.conciliadoPor = autor;
    this.motivoManual = normalizarOpcional(motivoManual);
  }

  public void conciliarComTransferencia(
      TransferenciaInterna transferencia,
      MetodoConciliacao metodo,
      Usuario autor,
      String motivoManual) {
    limparVinculos();
    this.transferencia = transferencia;
    this.statusConciliacao = StatusConciliacao.CONCILIADO;
    this.metodo = metodo;
    this.conciliadoPor = autor;
    this.motivoManual = normalizarOpcional(motivoManual);
  }

  public void marcarAmbiguo() {
    this.statusConciliacao = StatusConciliacao.AMBIGUO;
  }

  public void marcarSemCorrespondente() {
    this.statusConciliacao = StatusConciliacao.SEM_CORRESPONDENTE;
  }

  public void marcarIgnorado(Usuario autor, String motivoManual) {
    limparVinculos();
    this.statusConciliacao = StatusConciliacao.IGNORADO;
    this.metodo = MetodoConciliacao.MANUAL;
    this.conciliadoPor = autor;
    this.motivoManual = normalizarOpcional(motivoManual);
  }

  private void limparVinculos() {
    this.despesa = null;
    this.entrada = null;
    this.transferencia = null;
  }

  private static String truncar(String s, int max) {
    return s.length() <= max ? s : s.substring(0, max);
  }

  private static String normalizarOpcional(String s) {
    return s == null || s.isBlank() ? null : s.trim();
  }

  public Long getId() {
    return id;
  }

  public Conta getConta() {
    return conta;
  }

  public ImportacaoExtrato getImportacao() {
    return importacao;
  }

  public String getFitid() {
    return fitid;
  }

  public LocalDate getData() {
    return data;
  }

  public BigDecimal getValor() {
    return valor;
  }

  public String getMemo() {
    return memo;
  }

  public String getArquivoOrigem() {
    return arquivoOrigem;
  }

  public OffsetDateTime getImportadoEm() {
    return importadoEm;
  }

  public StatusConciliacao getStatusConciliacao() {
    return statusConciliacao;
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

  public Usuario getConciliadoPor() {
    return conciliadoPor;
  }

  public MetodoConciliacao getMetodo() {
    return metodo;
  }

  public String getMotivoManual() {
    return motivoManual;
  }
}
