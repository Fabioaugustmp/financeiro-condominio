package br.com.condominio.financeiro.entrada;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EntradaRepository
    extends JpaRepository<Entrada, Long>, JpaSpecificationExecutor<Entrada>, EntradaTotais {

  @Query(value = "SELECT nextval('entrada_codigo_seq')", nativeQuery = true)
  long proximoNumeroCodigo();

  Optional<Entrada> findByCodigo(String codigo);

  @Query(
      """
      SELECT e FROM Entrada e
      JOIN FETCH e.conta
      ORDER BY e.competencia DESC, e.data DESC, e.id DESC
      """)
  List<Entrada> findTodasDetalhadas();

  @Query(
      """
      SELECT e FROM Entrada e
      JOIN FETCH e.conta
      WHERE e.competencia = :competencia
      ORDER BY e.data DESC, e.id DESC
      """)
  List<Entrada> findPorCompetenciaDetalhadas(@Param("competencia") LocalDate competencia);

  @Query(
      """
      SELECT e FROM Entrada e
      JOIN FETCH e.conta
      WHERE e.conta.id = :contaId
        AND e.status = br.com.condominio.financeiro.entrada.StatusEntrada.LANCADA
        AND e.data BETWEEN :inicio AND :fim
      ORDER BY e.data ASC, e.id ASC
      """)
  List<Entrada> findCandidatasConciliacao(
      @Param("contaId") Long contaId,
      @Param("inicio") LocalDate inicio,
      @Param("fim") LocalDate fim);

  @Query(
      """
      SELECT e FROM Entrada e
      JOIN FETCH e.conta
      WHERE (:contaId IS NULL OR e.conta.id = :contaId)
        AND e.status = br.com.condominio.financeiro.entrada.StatusEntrada.LANCADA
      ORDER BY e.data DESC, e.id DESC
      """)
  List<Entrada> findParaConciliacaoManual(@Param("contaId") Long contaId);

  @Query(
      """
      SELECT COALESCE(SUM(e.valor), 0) FROM Entrada e
      WHERE e.conta.id = :contaId
        AND e.data BETWEEN :inicio AND :fim
      """)
  BigDecimal somarValorAte(
      @Param("contaId") Long contaId,
      @Param("inicio") LocalDate inicio,
      @Param("fim") LocalDate fim);

  @Query(
      """
      SELECT e FROM Entrada e
      JOIN FETCH e.conta
      WHERE e.data BETWEEN :inicio AND :fim
        AND e.origem <> br.com.condominio.financeiro.entrada.OrigemEntrada.TRANSFERENCIA_INTERNA
      ORDER BY e.data DESC, e.id DESC
      """)
  List<Entrada> findNoPeriodoParaRelatorio(
      @Param("inicio") LocalDate inicio, @Param("fim") LocalDate fim);
}
