package br.com.condominio.financeiro.despesa;

import java.time.LocalDate;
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
}
