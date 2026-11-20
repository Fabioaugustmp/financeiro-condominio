package br.com.condominio.financeiro.comum;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import org.hibernate.envers.RevisionEntity;
import org.hibernate.envers.RevisionNumber;
import org.hibernate.envers.RevisionTimestamp;

/** Revisão do Envers (tabela {@code revinfo}), estendida com o e-mail de quem fez a alteração. */
@Entity
@Table(name = "revinfo")
@RevisionEntity(RevisaoListener.class)
public class RevisaoAuditoria {

  @Id
  @RevisionNumber
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "revinfo_seq")
  @SequenceGenerator(name = "revinfo_seq", sequenceName = "revinfo_seq", allocationSize = 50)
  private long id;

  @RevisionTimestamp
  @Column(name = "revtstmp", nullable = false)
  private long revtstmp;

  @Column(name = "email", length = 254)
  private String email;

  public long getId() {
    return id;
  }

  public long getRevtstmp() {
    return revtstmp;
  }

  /** E-mail de quem fez a alteração; vazio quando a alteração não veio de um usuário. */
  public String getEmail() {
    return email;
  }

  void setEmail(String email) {
    this.email = email;
  }
}
