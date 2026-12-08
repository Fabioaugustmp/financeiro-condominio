package br.com.condominio.financeiro.cadastro.contrato;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ContratoRepository extends JpaRepository<Contrato, Long> {

  List<Contrato> findAllByOrderByObjetoAsc();

  List<Contrato> findByFornecedorIdAndCategoriaId(Long fornecedorId, Long categoriaId);

  boolean existsByFornecedorIdAndObjetoIgnoreCase(Long fornecedorId, String objeto);
}
