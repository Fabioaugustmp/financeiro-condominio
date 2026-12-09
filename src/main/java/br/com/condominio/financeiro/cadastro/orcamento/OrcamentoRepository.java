package br.com.condominio.financeiro.cadastro.orcamento;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrcamentoRepository extends JpaRepository<Orcamento, Long> {

  List<Orcamento> findByAnoAndCategoriaIdOrderByMesAsc(int ano, Long categoriaId);

  Optional<Orcamento> findByAnoAndCategoriaIdAndMes(int ano, Long categoriaId, int mes);

  @Query("SELECT SUM(o.valorPrevisto) FROM Orcamento o WHERE o.ano = :ano AND o.mes = :mes")
  BigDecimal somarPrevistoPorAnoEMes(@Param("ano") int ano, @Param("mes") int mes);
}
