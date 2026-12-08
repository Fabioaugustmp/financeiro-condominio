package br.com.condominio.financeiro.entrada;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TransferenciaInternaRepository extends JpaRepository<TransferenciaInterna, Long> {

  @Query(value = "SELECT nextval('transferencia_codigo_seq')", nativeQuery = true)
  long proximoNumeroCodigo();

  Optional<TransferenciaInterna> findByCodigo(String codigo);

  boolean existsByOrigemMigracaoCodigo(String origemMigracaoCodigo);

  @Query(
      """
      SELECT t FROM TransferenciaInterna t
      JOIN FETCH t.contaOrigem
      JOIN FETCH t.contaDestino
      ORDER BY t.competencia DESC, t.data DESC, t.id DESC
      """)
  List<TransferenciaInterna> findTodasDetalhadas();

  @Query(
      """
      SELECT t FROM TransferenciaInterna t
      JOIN FETCH t.contaOrigem
      JOIN FETCH t.contaDestino
      WHERE t.competencia = :competencia
      ORDER BY t.data DESC, t.id DESC
      """)
  List<TransferenciaInterna> findPorCompetenciaDetalhadas(
      @Param("competencia") LocalDate competencia);

  @Query(
      """
      SELECT t FROM TransferenciaInterna t
      JOIN FETCH t.contaOrigem
      JOIN FETCH t.contaDestino
      WHERE t.contaOrigem.id = :contaId
        AND t.status IN (
          br.com.condominio.financeiro.entrada.StatusEntrada.LANCADA,
          br.com.condominio.financeiro.entrada.StatusEntrada.CONCILIADA
        )
        AND t.data BETWEEN :inicio AND :fim
      ORDER BY t.data ASC, t.id ASC
      """)
  List<TransferenciaInterna> findCandidatasSaidaConciliacao(
      @Param("contaId") Long contaId,
      @Param("inicio") LocalDate inicio,
      @Param("fim") LocalDate fim);

  @Query(
      """
      SELECT t FROM TransferenciaInterna t
      JOIN FETCH t.contaOrigem
      JOIN FETCH t.contaDestino
      WHERE t.contaDestino.id = :contaId
        AND t.status IN (
          br.com.condominio.financeiro.entrada.StatusEntrada.LANCADA,
          br.com.condominio.financeiro.entrada.StatusEntrada.CONCILIADA
        )
        AND t.data BETWEEN :inicio AND :fim
      ORDER BY t.data ASC, t.id ASC
      """)
  List<TransferenciaInterna> findCandidatasEntradaConciliacao(
      @Param("contaId") Long contaId,
      @Param("inicio") LocalDate inicio,
      @Param("fim") LocalDate fim);
}
