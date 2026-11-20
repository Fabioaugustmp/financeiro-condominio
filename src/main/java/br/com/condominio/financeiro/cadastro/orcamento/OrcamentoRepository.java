package br.com.condominio.financeiro.cadastro.orcamento;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrcamentoRepository extends JpaRepository<Orcamento, Long> {

  List<Orcamento> findByAnoAndCategoriaIdOrderByMesAsc(int ano, Long categoriaId);

  Optional<Orcamento> findByAnoAndCategoriaIdAndMes(int ano, Long categoriaId, int mes);
}
