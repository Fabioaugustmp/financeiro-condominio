package br.com.condominio.financeiro.aprovacao;

import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.usuario.Perfil;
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
import java.time.OffsetDateTime;
import org.hibernate.annotations.Immutable;

/**
 * Registro imutável (somente inserção) de aprovação ou recusa de uma despesa (FIN-039). O banco
 * bloqueia {@code UPDATE} e {@code DELETE} via privilégios revogados e trigger.
 */
@Entity
@Table(name = "aprovacao")
@Immutable
public class Aprovacao {

  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "aprovacao_seq")
  @SequenceGenerator(name = "aprovacao_seq", sequenceName = "aprovacao_seq", allocationSize = 50)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "despesa_id", nullable = false, updatable = false)
  private Despesa despesa;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "usuario_id", nullable = false, updatable = false)
  private Usuario usuario;

  @Enumerated(EnumType.STRING)
  @Column(name = "perfil_no_momento", nullable = false, updatable = false, length = 20)
  private Perfil perfilNoMomento;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, updatable = false, length = 20)
  private DecisaoAprovacao decisao;

  @Column(updatable = false, columnDefinition = "text")
  private String motivo;

  @Column(name = "data_hora", nullable = false, updatable = false)
  private OffsetDateTime dataHora;

  @Column(name = "criado_em", nullable = false, updatable = false)
  private OffsetDateTime criadoEm;

  @Column(name = "criado_por", updatable = false, length = 254)
  private String criadoPor;

  protected Aprovacao() {
    // exigido pelo JPA
  }

  public static Aprovacao aprovada(
      Despesa despesa, Usuario usuario, Perfil perfilNoMomento, OffsetDateTime momento) {
    Aprovacao a = new Aprovacao();
    a.despesa = despesa;
    a.usuario = usuario;
    a.perfilNoMomento = perfilNoMomento;
    a.decisao = DecisaoAprovacao.APROVADA;
    a.dataHora = momento;
    a.criadoEm = momento;
    a.criadoPor = usuario.getEmail();
    return a;
  }

  public static Aprovacao recusada(
      Despesa despesa,
      Usuario usuario,
      Perfil perfilNoMomento,
      String motivo,
      OffsetDateTime momento) {
    Aprovacao a = new Aprovacao();
    a.despesa = despesa;
    a.usuario = usuario;
    a.perfilNoMomento = perfilNoMomento;
    a.decisao = DecisaoAprovacao.RECUSADA;
    a.motivo = motivo == null ? null : motivo.trim();
    a.dataHora = momento;
    a.criadoEm = momento;
    a.criadoPor = usuario.getEmail();
    return a;
  }

  public Long getId() {
    return id;
  }

  public Despesa getDespesa() {
    return despesa;
  }

  public Usuario getUsuario() {
    return usuario;
  }

  public Perfil getPerfilNoMomento() {
    return perfilNoMomento;
  }

  public DecisaoAprovacao getDecisao() {
    return decisao;
  }

  public String getMotivo() {
    return motivo;
  }

  public OffsetDateTime getDataHora() {
    return dataHora;
  }

  public OffsetDateTime getCriadoEm() {
    return criadoEm;
  }

  public String getCriadoPor() {
    return criadoPor;
  }
}
