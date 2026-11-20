package br.com.condominio.financeiro.comum;

import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.MappedSuperclass;
import java.time.OffsetDateTime;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * Campos de auditoria de todas as entidades de negócio. Preenchidos pelo Spring Data: o autor vem
 * de {@code UsuarioAtual} (e-mail) e as datas do relógio do sistema.
 */
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
public abstract class BaseEntity {

  @CreatedDate
  @Column(name = "criado_em", nullable = false, updatable = false)
  private OffsetDateTime criadoEm;

  @CreatedBy
  @Column(name = "criado_por", updatable = false, length = 254)
  private String criadoPor;

  @LastModifiedDate
  @Column(name = "atualizado_em")
  private OffsetDateTime atualizadoEm;

  public OffsetDateTime getCriadoEm() {
    return criadoEm;
  }

  public String getCriadoPor() {
    return criadoPor;
  }

  public OffsetDateTime getAtualizadoEm() {
    return atualizadoEm;
  }
}
