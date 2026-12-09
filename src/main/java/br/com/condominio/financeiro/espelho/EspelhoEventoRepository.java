package br.com.condominio.financeiro.espelho;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EspelhoEventoRepository extends JpaRepository<EspelhoEvento, Long> {

  @Query(
      """
      SELECT e FROM EspelhoEvento e
      WHERE e.status = :status
        AND (e.proximaTentativaEm IS NULL OR e.proximaTentativaEm <= :agora)
      ORDER BY e.criadoEm ASC, e.id ASC
      """)
  List<EspelhoEvento> findProntosParaEnvio(
      @Param("status") StatusEspelhoEvento status, @Param("agora") OffsetDateTime agora);

  List<EspelhoEvento> findByStatusOrderByCriadoEmAscIdAsc(StatusEspelhoEvento status);

  List<EspelhoEvento> findByStatusInOrderByCriadoEmDescIdDesc(
      Collection<StatusEspelhoEvento> statuses);

  List<EspelhoEvento> findAllByOrderByCriadoEmDescIdDesc();

  long countByStatusIn(Collection<StatusEspelhoEvento> statuses);

  List<EspelhoEvento> findByFinIdOrderByIdAsc(String finId);
}
