package br.com.condominio.financeiro.extrato;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LancamentoExtratoRepository extends JpaRepository<LancamentoExtrato, Long> {

  boolean existsByContaIdAndFitid(Long contaId, String fitid);

  long countByContaId(Long contaId);

  @Query(
      """
      SELECT l FROM LancamentoExtrato l
      JOIN FETCH l.conta
      LEFT JOIN FETCH l.despesa d
      LEFT JOIN FETCH d.fornecedor
      LEFT JOIN FETCH l.entrada
      LEFT JOIN FETCH l.transferencia
      LEFT JOIN FETCH l.conciliadoPor
      WHERE (:contaId IS NULL OR l.conta.id = :contaId)
      ORDER BY l.data DESC, l.id DESC
      """)
  List<LancamentoExtrato> findDetalhados(@Param("contaId") Long contaId);

  @Query(
      """
      SELECT l FROM LancamentoExtrato l
      JOIN FETCH l.conta
      WHERE l.statusConciliacao IN :statuses
        AND (:contaId IS NULL OR l.conta.id = :contaId)
      ORDER BY l.data ASC, l.id ASC
      """)
  List<LancamentoExtrato> findParaConciliar(
      @Param("statuses") Collection<StatusConciliacao> statuses, @Param("contaId") Long contaId);

  boolean existsByDespesaId(Long despesaId);

  boolean existsByEntradaId(Long entradaId);

  boolean existsByTransferenciaIdAndContaId(Long transferenciaId, Long contaId);

  @Query(
      """
      SELECT l FROM LancamentoExtrato l
      WHERE l.data BETWEEN :inicio AND :fim
      """)
  List<LancamentoExtrato> findPorPeriodo(
      @Param("inicio") LocalDate inicio, @Param("fim") LocalDate fim);

  @Query(
      """
      SELECT COUNT(l) FROM LancamentoExtrato l
      WHERE l.statusConciliacao = br.com.condominio.financeiro.extrato.StatusConciliacao.SEM_CORRESPONDENTE
        AND l.valor < 0
      """)
  long countSaidasSemCorrespondente();

  long countByStatusConciliacao(StatusConciliacao statusConciliacao);

  @Query(
      """
      SELECT l FROM LancamentoExtrato l
      JOIN FETCH l.conta
      LEFT JOIN FETCH l.conciliadoPor
      WHERE l.despesa.id = :despesaId
      """)
  Optional<LancamentoExtrato> findDetalhadoPorDespesaId(@Param("despesaId") Long despesaId);
}
