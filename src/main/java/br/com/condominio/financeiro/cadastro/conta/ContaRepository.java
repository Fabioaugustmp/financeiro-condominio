package br.com.condominio.financeiro.cadastro.conta;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ContaRepository extends JpaRepository<Conta, Long> {

  List<Conta> findAllByOrderByNomeAsc();

  boolean existsByNomeIgnoreCase(String nome);

  boolean existsByNomeIgnoreCaseAndIdNot(String nome, Long id);
}
