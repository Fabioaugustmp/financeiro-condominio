package br.com.condominio.financeiro.cadastro.contrato;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ContratoRepository extends JpaRepository<Contrato, Long> {

  List<Contrato> findAllByOrderByObjetoAsc();

  boolean existsByFornecedorIdAndObjetoIgnoreCase(Long fornecedorId, String objeto);
}
