package br.com.condominio.financeiro.fechamento;

import br.com.condominio.financeiro.comum.BaseEntity;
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
import java.time.LocalDate;
import java.time.OffsetDateTime;
import org.hibernate.envers.Audited;

/**
 * Fechamento mensal das contas do condomínio (FIN-055, FIN-056). Depois de fechado pelo {@code
 * FINANCEIRO}, o {@code REVISOR} assina. Não existe reabertura: correção vira estorno no mês
 * aberto.
 */
@Entity
@Table(name = "fechamento")
@Audited
public class Fechamento extends BaseEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "fechamento_seq")
  @SequenceGenerator(name = "fechamento_seq", sequenceName = "fechamento_seq", allocationSize = 50)
  private Long id;

  @Column(nullable = false, unique = true)
  private LocalDate mes;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "fechado_por_id", nullable = false)
  private Usuario fechadoPor;

  @Column(name = "fechado_em", nullable = false)
  private OffsetDateTime fechadoEm;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "assinado_por_id")
  private Usuario assinadoPor;

  @Column(name = "assinado_em")
  private OffsetDateTime assinadoEm;

  @Column(nullable = false, columnDefinition = "text")
  private String saldos;

  @Column(columnDefinition = "text")
  private String observacoes;

  protected Fechamento() {
    // exigido pelo JPA
  }

  public static Fechamento fechar(
      LocalDate mes,
      Usuario fechadoPor,
      OffsetDateTime fechadoEm,
      String saldosJson,
      String observacoes) {
    Fechamento f = new Fechamento();
    f.mes = mes.withDayOfMonth(1);
    f.fechadoPor = fechadoPor;
    f.fechadoEm = fechadoEm;
    f.saldos = saldosJson;
    f.observacoes = observacoes == null || observacoes.isBlank() ? null : observacoes.trim();
    return f;
  }

  public void assinar(Usuario revisor, OffsetDateTime momento, String observacaoRevisor) {
    this.assinadoPor = revisor;
    this.assinadoEm = momento;
    if (observacaoRevisor != null && !observacaoRevisor.isBlank()) {
      String nova = observacaoRevisor.trim();
      this.observacoes =
          this.observacoes == null || this.observacoes.isBlank()
              ? nova
              : this.observacoes + "\nRevisor: " + nova;
    }
  }

  public boolean isAssinado() {
    return assinadoEm != null;
  }

  public Long getId() {
    return id;
  }

  public LocalDate getMes() {
    return mes;
  }

  public Usuario getFechadoPor() {
    return fechadoPor;
  }

  public OffsetDateTime getFechadoEm() {
    return fechadoEm;
  }

  public Usuario getAssinadoPor() {
    return assinadoPor;
  }

  public OffsetDateTime getAssinadoEm() {
    return assinadoEm;
  }

  public String getSaldos() {
    return saldos;
  }

  public String getObservacoes() {
    return observacoes;
  }
}
