package br.com.condominio.financeiro.fechamento;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FechamentoRepository extends JpaRepository<Fechamento, Long> {

  boolean existsByMes(LocalDate mes);

  Optional<Fechamento> findByMes(LocalDate mes);

  @Query(
      """
      SELECT f FROM Fechamento f
      JOIN FETCH f.fechadoPor
      LEFT JOIN FETCH f.assinadoPor
      WHERE f.mes = :mes
      """)
  Optional<Fechamento> findDetalhadoPorMes(@Param("mes") LocalDate mes);

  @Query(
      """
      SELECT f FROM Fechamento f
      JOIN FETCH f.fechadoPor
      LEFT JOIN FETCH f.assinadoPor
      ORDER BY f.mes DESC
      """)
  List<Fechamento> findTodosDetalhados();

  long countByAssinadoEmIsNull();

  @Query(
      """
      SELECT f FROM Fechamento f
      JOIN FETCH f.fechadoPor
      JOIN FETCH f.assinadoPor
      WHERE f.assinadoEm IS NOT NULL
      ORDER BY f.mes DESC
      """)
  List<Fechamento> findAssinados();
}
