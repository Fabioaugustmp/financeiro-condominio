package br.com.condominio.financeiro.despesa;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ComprovanteRepository extends JpaRepository<Comprovante, Long> {

  @Query("SELECT c FROM Comprovante c LEFT JOIN FETCH c.despesa WHERE c.id = :id")
  Optional<Comprovante> findDetalhadoComDespesaById(@Param("id") Long id);

  @Query(
      "SELECT c FROM Comprovante c JOIN FETCH c.despesa WHERE c.arquivoChave = :arquivoChave ORDER BY c.id ASC")
  List<Comprovante> findDetalhadosComDespesaPorArquivoChave(
      @Param("arquivoChave") String arquivoChave);

  List<Comprovante> findByDespesaIdOrderByIdAsc(Long despesaId);

  List<Comprovante> findByDespesaIdInOrderByIdAsc(List<Long> despesaIds);

  List<Comprovante> findByEntradaIdOrderByIdAsc(Long entradaId);

  List<Comprovante> findByTransferenciaIdOrderByIdAsc(Long transferenciaId);

  boolean existsByDespesaIdAndTipo(Long despesaId, TipoComprovante tipo);

  boolean existsBySha256AndDespesaIdNot(String sha256, Long despesaId);

  boolean existsBySha256AndDespesaIdNotAndDespesaStatusNot(
      String sha256, Long despesaId, StatusDespesa statusExcluido);
}
