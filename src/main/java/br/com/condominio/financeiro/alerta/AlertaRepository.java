package br.com.condominio.financeiro.alerta;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AlertaRepository
    extends JpaRepository<Alerta, Long>, JpaSpecificationExecutor<Alerta> {

  @Query("SELECT DISTINCT a.regra FROM Alerta a ORDER BY a.regra")
  List<String> findRegrasDistintas();

  boolean existsByDespesaIdAndRegraAndMensagem(Long despesaId, String regra, String mensagem);

  @Query(
      """
      SELECT a FROM Alerta a
      JOIN FETCH a.despesa d
      JOIN FETCH d.fornecedor
      LEFT JOIN FETCH a.respondidoPor
      WHERE d.id = :despesaId
      ORDER BY a.criadoEm ASC, a.id ASC
      """)
  List<Alerta> findDetalhadosPorDespesa(@Param("despesaId") Long despesaId);

  @Query(
      """
      SELECT a FROM Alerta a
      WHERE a.despesa.id IN :despesaIds
      ORDER BY a.criadoEm ASC, a.id ASC
      """)
  List<Alerta> findPorDespesas(@Param("despesaIds") List<Long> despesaIds);

  @Query(
      """
      SELECT a FROM Alerta a
      JOIN FETCH a.despesa d
      JOIN FETCH d.fornecedor
      LEFT JOIN FETCH a.respondidoPor
      ORDER BY CASE WHEN a.respondidoEm IS NULL THEN 0 ELSE 1 END, a.criadoEm DESC, a.id DESC
      """)
  List<Alerta> findTodosDetalhados();

  @Query(
      """
      SELECT a FROM Alerta a
      JOIN FETCH a.despesa d
      JOIN FETCH d.fornecedor
      LEFT JOIN FETCH a.respondidoPor
      WHERE a.respondidoEm IS NULL
        AND d.status <> br.com.condominio.financeiro.despesa.StatusDespesa.CANCELADA
      ORDER BY a.criadoEm DESC, a.id DESC
      """)
  List<Alerta> findPendentesDetalhados();

  @Query(
      """
      SELECT a FROM Alerta a
      JOIN FETCH a.despesa d
      JOIN FETCH d.fornecedor
      LEFT JOIN FETCH a.respondidoPor
      WHERE a.id = :id
      """)
  Optional<Alerta> findDetalhadoById(@Param("id") Long id);

  long countByDespesaIdAndRespondidoEmIsNull(Long despesaId);

  @Query(
      """
      SELECT COUNT(a) FROM Alerta a
      WHERE a.respondidoEm IS NULL
        AND a.despesa.status <> br.com.condominio.financeiro.despesa.StatusDespesa.CANCELADA
      """)
  long countPendentes();

  @Query(
      """
      SELECT COUNT(a) FROM Alerta a
      WHERE a.respondidoEm IS NULL
        AND a.despesa.competencia = :competencia
        AND a.despesa.status <> br.com.condominio.financeiro.despesa.StatusDespesa.CANCELADA
      """)
  long countPendentesPorCompetencia(@Param("competencia") LocalDate competencia);

  void deleteByDespesaId(Long despesaId);
}
