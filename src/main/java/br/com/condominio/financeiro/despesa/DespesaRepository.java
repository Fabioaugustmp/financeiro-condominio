package br.com.condominio.financeiro.despesa;

import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DespesaRepository
    extends JpaRepository<Despesa, Long>, JpaSpecificationExecutor<Despesa> {

  @Query(value = "SELECT nextval('despesa_codigo_seq')", nativeQuery = true)
  long proximoNumeroCodigo();

  @Query(
      value =
          "SELECT setval('despesa_codigo_seq', GREATEST((SELECT last_value FROM despesa_codigo_seq), :numero), true)",
      nativeQuery = true)
  long garantirSequenciaCodigoMinima(@Param("numero") long numero);

  Optional<Despesa> findByCodigo(String codigo);

  List<Despesa> findByTransferenciaMigradaTrueOrderByCodigoAsc();

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT d FROM Despesa d WHERE d.id = :id")
  Optional<Despesa> findByIdComLock(@Param("id") Long id);

  boolean existsByCodigo(String codigo);

  boolean existsByEstornoDeIdAndStatusNotIn(
      Long estornoDeId, Collection<StatusDespesa> statusExcluidos);

  boolean existsByFornecedorIdAndNfNumeroAndParcelaAndCompetenciaAndStatusNot(
      Long fornecedorId,
      String nfNumero,
      int parcela,
      LocalDate competencia,
      StatusDespesa statusExcluido);

  boolean existsByFornecedorIdAndNfNumeroAndParcelaAndCompetenciaAndStatusNotAndIdNot(
      Long fornecedorId,
      String nfNumero,
      int parcela,
      LocalDate competencia,
      StatusDespesa statusExcluido,
      Long id);

  boolean existsByContratoIdAndParcelaAndStatusNotIn(
      Long contratoId, int parcela, Collection<StatusDespesa> statusExcluidos);

  boolean existsByContratoIdAndParcelaAndStatusNotInAndIdNot(
      Long contratoId, int parcela, Collection<StatusDespesa> statusExcluidos, Long id);

  boolean existsByContratoIdAndParcelaAndCompetenciaNotAndStatusNotIn(
      Long contratoId,
      int parcela,
      LocalDate competencia,
      Collection<StatusDespesa> statusExcluidos);

  boolean existsByContratoIdAndParcelaAndCompetenciaNotAndStatusNotInAndIdNot(
      Long contratoId,
      int parcela,
      LocalDate competencia,
      Collection<StatusDespesa> statusExcluidos,
      Long id);

  @Query(
      """
      SELECT d.valorTotal FROM Despesa d
      WHERE d.fornecedor.id = :fornecedorId
        AND d.categoria.id = :categoriaId
        AND d.competencia >= :inicio
        AND d.competencia <= :fim
        AND d.status NOT IN :statusExcluidos
        AND (:idIgnorado IS NULL OR d.id <> :idIgnorado)
      """)
  List<BigDecimal> findValoresRecorrentes(
      @Param("fornecedorId") Long fornecedorId,
      @Param("categoriaId") Long categoriaId,
      @Param("inicio") LocalDate inicio,
      @Param("fim") LocalDate fim,
      @Param("statusExcluidos") Collection<StatusDespesa> statusExcluidos,
      @Param("idIgnorado") Long idIgnorado);

  @Query(
      """
      SELECT d FROM Despesa d
      WHERE d.contrato.id = :contratoId
        AND d.competencia < :competencia
        AND d.status NOT IN :statusExcluidos
        AND (:idIgnorado IS NULL OR d.id <> :idIgnorado)
      ORDER BY d.competencia DESC, d.id DESC
      """)
  List<Despesa> findAnterioresDoContrato(
      @Param("contratoId") Long contratoId,
      @Param("competencia") LocalDate competencia,
      @Param("statusExcluidos") Collection<StatusDespesa> statusExcluidos,
      @Param("idIgnorado") Long idIgnorado);

  @Query(
      """
      SELECT COUNT(d) > 0 FROM Despesa d
      WHERE d.fornecedor.id = :fornecedorId
        AND d.categoria.id = :categoriaId
        AND d.competencia = :competencia
        AND d.status NOT IN :statusExcluidos
        AND (:idIgnorado IS NULL OR d.id <> :idIgnorado)
      """)
  boolean existsOutraNaMesmaCompetencia(
      @Param("fornecedorId") Long fornecedorId,
      @Param("categoriaId") Long categoriaId,
      @Param("competencia") LocalDate competencia,
      @Param("statusExcluidos") Collection<StatusDespesa> statusExcluidos,
      @Param("idIgnorado") Long idIgnorado);

  List<Despesa> findByContratoIdOrderByCompetenciaDescIdDesc(Long contratoId);

  @Query(
      """
      SELECT d FROM Despesa d
      JOIN FETCH d.fornecedor
      JOIN FETCH d.categoria
      LEFT JOIN FETCH d.lancadoPor
      WHERE d.status = br.com.condominio.financeiro.despesa.StatusDespesa.LANCADA
      ORDER BY CASE WHEN d.vencimento IS NULL THEN 1 ELSE 0 END,
               d.vencimento ASC,
               d.dataLancamento ASC,
               d.id ASC
      """)
  List<Despesa> findAguardandoAprovacao();

  @Query(
      """
      SELECT d FROM Despesa d
      JOIN FETCH d.fornecedor
      JOIN FETCH d.categoria
      LEFT JOIN FETCH d.conta
      LEFT JOIN FETCH d.lancadoPor
      WHERE d.status = br.com.condominio.financeiro.despesa.StatusDespesa.APROVADA
      ORDER BY CASE WHEN d.vencimento IS NULL THEN 1 ELSE 0 END,
               d.vencimento ASC,
               d.dataLancamento ASC,
               d.id ASC
      """)
  List<Despesa> findAprovadasParaPagamento();

  @Query(
      """
      SELECT d FROM Despesa d
      JOIN FETCH d.fornecedor
      JOIN FETCH d.categoria
      WHERE d.conta.id = :contaId
        AND d.status IN (
            br.com.condominio.financeiro.despesa.StatusDespesa.PAGA,
            br.com.condominio.financeiro.despesa.StatusDespesa.MIGRADA
        )
        AND d.dataPagamento BETWEEN :inicio AND :fim
      ORDER BY d.dataPagamento ASC, d.id ASC
      """)
  List<Despesa> findCandidatasConciliacao(
      @Param("contaId") Long contaId,
      @Param("inicio") LocalDate inicio,
      @Param("fim") LocalDate fim);

  @Query(
      """
      SELECT d FROM Despesa d
      JOIN FETCH d.fornecedor
      JOIN FETCH d.categoria
      LEFT JOIN FETCH d.conta
      WHERE (:contaId IS NULL OR d.conta.id = :contaId)
        AND d.status IN (
            br.com.condominio.financeiro.despesa.StatusDespesa.PAGA,
            br.com.condominio.financeiro.despesa.StatusDespesa.MIGRADA
        )
      ORDER BY d.dataPagamento DESC, d.id DESC
      """)
  List<Despesa> findParaConciliacaoManual(@Param("contaId") Long contaId);

  @Query(
      """
      SELECT MAX(d.parcela) FROM Despesa d
      WHERE d.contrato.id = :contratoId
        AND d.status IN :statusPagos
      """)
  Integer findMaiorParcelaPaga(
      @Param("contratoId") Long contratoId,
      @Param("statusPagos") Collection<StatusDespesa> statusPagos);

  @Query(
      """
      SELECT COALESCE(SUM(d.valorLiquido), 0) FROM Despesa d
      WHERE d.conta.id = :contaId
        AND d.status IN (
            br.com.condominio.financeiro.despesa.StatusDespesa.PAGA,
            br.com.condominio.financeiro.despesa.StatusDespesa.CONCILIADA,
            br.com.condominio.financeiro.despesa.StatusDespesa.MIGRADA
        )
        AND d.dataPagamento BETWEEN :inicio AND :fim
      """)
  BigDecimal somarValorLiquidoPagoAte(
      @Param("contaId") Long contaId,
      @Param("inicio") LocalDate inicio,
      @Param("fim") LocalDate fim);

  @Query(
      """
      SELECT COALESCE(SUM(d.valorTotal), 0) FROM Despesa d
      WHERE d.categoria.id = :categoriaId
        AND d.competencia = :competencia
        AND d.status NOT IN (
            br.com.condominio.financeiro.despesa.StatusDespesa.RASCUNHO,
            br.com.condominio.financeiro.despesa.StatusDespesa.RECUSADA,
            br.com.condominio.financeiro.despesa.StatusDespesa.CANCELADA
        )
      """)
  BigDecimal somarValorTotalAtivoPorCategoriaECompetencia(
      @Param("categoriaId") Long categoriaId, @Param("competencia") LocalDate competencia);

  long countByStatus(StatusDespesa status);

  @Query(
      """
      SELECT COALESCE(SUM(d.valorLiquido), 0) FROM Despesa d
      WHERE d.status IN (
          br.com.condominio.financeiro.despesa.StatusDespesa.PAGA,
          br.com.condominio.financeiro.despesa.StatusDespesa.CONCILIADA,
          br.com.condominio.financeiro.despesa.StatusDespesa.MIGRADA
      )
        AND d.transferenciaMigrada = false
        AND d.dataPagamento BETWEEN :inicio AND :fim
      """)
  BigDecimal somarValorLiquidoPagoNoPeriodo(
      @Param("inicio") LocalDate inicio, @Param("fim") LocalDate fim);

  @Query(
      """
      SELECT COALESCE(SUM(d.valorLiquido), 0) FROM Despesa d
      WHERE d.status IN (
          br.com.condominio.financeiro.despesa.StatusDespesa.PAGA,
          br.com.condominio.financeiro.despesa.StatusDespesa.CONCILIADA,
          br.com.condominio.financeiro.despesa.StatusDespesa.MIGRADA
      )
        AND d.transferenciaMigrada = false
        AND d.origemRecurso = :origem
        AND d.dataPagamento BETWEEN :inicio AND :fim
      """)
  BigDecimal somarValorLiquidoPagoPorOrigemNoPeriodo(
      @Param("origem") OrigemRecurso origem,
      @Param("inicio") LocalDate inicio,
      @Param("fim") LocalDate fim);

  @Query(
      """
      SELECT d.categoria.id AS categoriaId,
             d.categoria.nome AS categoriaNome,
             COALESCE(SUM(d.valorLiquido), 0) AS total
      FROM Despesa d
      WHERE d.status IN (
          br.com.condominio.financeiro.despesa.StatusDespesa.PAGA,
          br.com.condominio.financeiro.despesa.StatusDespesa.CONCILIADA,
          br.com.condominio.financeiro.despesa.StatusDespesa.MIGRADA
      )
        AND d.transferenciaMigrada = false
        AND d.dataPagamento BETWEEN :inicio AND :fim
      GROUP BY d.categoria.id, d.categoria.nome
      ORDER BY SUM(d.valorLiquido) DESC, d.categoria.nome ASC
      """)
  List<TotalPorCategoria> somarPagoPorCategoriaNoPeriodo(
      @Param("inicio") LocalDate inicio, @Param("fim") LocalDate fim);

  @Query(
      """
      SELECT d FROM Despesa d
      JOIN FETCH d.fornecedor
      LEFT JOIN FETCH d.contrato
      WHERE d.status IN (
          br.com.condominio.financeiro.despesa.StatusDespesa.LANCADA,
          br.com.condominio.financeiro.despesa.StatusDespesa.APROVADA
      )
        AND d.vencimento BETWEEN :inicio AND :fim
      ORDER BY d.vencimento ASC, d.id ASC
      """)
  List<Despesa> findAbertasVencendoEntre(
      @Param("inicio") LocalDate inicio, @Param("fim") LocalDate fim);

  @Query(
      """
      SELECT d FROM Despesa d
      JOIN FETCH d.contrato
      WHERE d.contrato.id IN :contratoIds
        AND d.status IN :statuses
      ORDER BY d.parcela DESC, d.dataPagamento DESC, d.id DESC
      """)
  List<Despesa> findPorContratosComStatus(
      @Param("contratoIds") Collection<Long> contratoIds,
      @Param("statuses") Collection<StatusDespesa> statuses);

  @Query(
      """
      SELECT d FROM Despesa d
      JOIN FETCH d.categoria c
      WHERE d.status IN (
          br.com.condominio.financeiro.despesa.StatusDespesa.PAGA,
          br.com.condominio.financeiro.despesa.StatusDespesa.CONCILIADA,
          br.com.condominio.financeiro.despesa.StatusDespesa.MIGRADA
      )
        AND d.transferenciaMigrada = false
        AND c.grupo <> br.com.condominio.financeiro.cadastro.categoria.GrupoCategoria.TRANSFERENCIA
        AND COALESCE(d.dataPagamento, d.competencia) BETWEEN :inicio AND :fim
      """)
  List<Despesa> findPagasParaRelatorioNoPeriodo(
      @Param("inicio") LocalDate inicio, @Param("fim") LocalDate fim);

  @Query(
      """
      SELECT d FROM Despesa d
      JOIN FETCH d.fornecedor
      JOIN FETCH d.categoria c
      WHERE d.status IN (
          br.com.condominio.financeiro.despesa.StatusDespesa.PAGA,
          br.com.condominio.financeiro.despesa.StatusDespesa.CONCILIADA,
          br.com.condominio.financeiro.despesa.StatusDespesa.MIGRADA
      )
        AND d.transferenciaMigrada = false
        AND c.grupo <> br.com.condominio.financeiro.cadastro.categoria.GrupoCategoria.TRANSFERENCIA
        AND d.origemRecurso = :origem
        AND COALESCE(d.dataPagamento, d.competencia) BETWEEN :inicio AND :fim
      ORDER BY COALESCE(d.dataPagamento, d.competencia) DESC, d.id DESC
      """)
  List<Despesa> findPagasPorOrigemNoPeriodo(
      @Param("origem") OrigemRecurso origem,
      @Param("inicio") LocalDate inicio,
      @Param("fim") LocalDate fim);

  @Query(
      """
      SELECT d FROM Despesa d
      JOIN FETCH d.fornecedor
      JOIN FETCH d.categoria c
      WHERE d.status IN (
          br.com.condominio.financeiro.despesa.StatusDespesa.PAGA,
          br.com.condominio.financeiro.despesa.StatusDespesa.CONCILIADA,
          br.com.condominio.financeiro.despesa.StatusDespesa.MIGRADA
      )
        AND d.transferenciaMigrada = false
        AND c.grupo <> br.com.condominio.financeiro.cadastro.categoria.GrupoCategoria.TRANSFERENCIA
        AND COALESCE(d.dataPagamento, d.competencia) BETWEEN :inicio AND :fim
      ORDER BY COALESCE(d.dataPagamento, d.competencia) DESC, d.id DESC
      """)
  List<Despesa> findPagasDetalhadasNoPeriodo(
      @Param("inicio") LocalDate inicio, @Param("fim") LocalDate fim);

  @Query(
      """
      SELECT d FROM Despesa d
      JOIN FETCH d.contrato
      WHERE d.contrato IS NOT NULL
        AND d.status IN (
            br.com.condominio.financeiro.despesa.StatusDespesa.PAGA,
            br.com.condominio.financeiro.despesa.StatusDespesa.CONCILIADA,
            br.com.condominio.financeiro.despesa.StatusDespesa.MIGRADA
        )
        AND d.transferenciaMigrada = false
      ORDER BY COALESCE(d.dataPagamento, d.competencia) ASC, d.id ASC
      """)
  List<Despesa> findPagasDeContratosOrdenadasCronologicamente();
}
