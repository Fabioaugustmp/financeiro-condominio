package br.com.condominio.financeiro.cadastro.conta;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ContaRepository extends JpaRepository<Conta, Long> {

  List<Conta> findAllByOrderByNomeAsc();

  Optional<Conta> findByNomeIgnoreCase(String nome);

  boolean existsByNomeIgnoreCase(String nome);

  boolean existsByNomeIgnoreCaseAndIdNot(String nome, Long id);
}
