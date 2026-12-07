package br.com.condominio.financeiro.despesa;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface DespesaRepository extends JpaRepository<Despesa, Long> {

  @Query(value = "SELECT nextval('despesa_codigo_seq')", nativeQuery = true)
  long proximoNumeroCodigo();

  Optional<Despesa> findByCodigo(String codigo);

  boolean existsByCodigo(String codigo);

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
}
