package br.com.condominio.financeiro.despesa;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ComprovanteRepository extends JpaRepository<Comprovante, Long> {

  List<Comprovante> findByDespesaIdOrderByIdAsc(Long despesaId);

  List<Comprovante> findByDespesaIdInOrderByIdAsc(List<Long> despesaIds);

  List<Comprovante> findByEntradaIdOrderByIdAsc(Long entradaId);

  List<Comprovante> findByTransferenciaIdOrderByIdAsc(Long transferenciaId);

  boolean existsByDespesaIdAndTipo(Long despesaId, TipoComprovante tipo);

  boolean existsBySha256AndDespesaIdNot(String sha256, Long despesaId);

  boolean existsBySha256AndDespesaIdNotAndDespesaStatusNot(
      String sha256, Long despesaId, StatusDespesa statusExcluido);
}
