package br.com.condominio.financeiro.comum;

import static br.com.condominio.financeiro.config.RelogioConfig.FUSO;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import org.hibernate.envers.AuditReaderFactory;
import org.hibernate.envers.RevisionType;
import org.hibernate.envers.query.AuditEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Leitura genérica do histórico de alterações gravado pelo Hibernate Envers. Devolve as revisões da
 * mais recente para a mais antiga, com momento no fuso de São Paulo e e-mail do autor.
 */
@Service
public class HistoricoEnvers {

  @PersistenceContext private EntityManager em;

  @Transactional(readOnly = true)
  @SuppressWarnings("unchecked")
  public <T> List<RevisaoEntidade<T>> listar(Class<T> tipo, Object id) {
    List<Object[]> linhas =
        AuditReaderFactory.get(em)
            .createQuery()
            .forRevisionsOfEntity(tipo, false, true)
            .add(AuditEntity.id().eq(id))
            .addOrder(AuditEntity.revisionNumber().desc())
            .getResultList();
    return linhas.stream().map(linha -> converter(tipo, linha)).toList();
  }

  private static <T> RevisaoEntidade<T> converter(Class<T> tipo, Object[] linha) {
    T estado = tipo.cast(linha[0]);
    RevisaoAuditoria revisao = (RevisaoAuditoria) linha[1];
    RevisionType tipoRevisao = (RevisionType) linha[2];
    OffsetDateTime momento =
        Instant.ofEpochMilli(revisao.getRevtstmp()).atZone(FUSO).toOffsetDateTime();
    String autor =
        revisao.getEmail() == null || revisao.getEmail().isBlank()
            ? "Sistema / carga inicial"
            : revisao.getEmail();
    String acao =
        switch (tipoRevisao) {
          case ADD -> "Criado";
          case MOD -> "Alterado";
          case DEL -> "Removido";
        };
    return new RevisaoEntidade<>(revisao.getId(), momento, autor, acao, estado);
  }
}
