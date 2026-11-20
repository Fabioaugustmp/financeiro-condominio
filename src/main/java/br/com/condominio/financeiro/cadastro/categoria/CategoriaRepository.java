package br.com.condominio.financeiro.cadastro.categoria;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CategoriaRepository extends JpaRepository<Categoria, Long> {

  List<Categoria> findAllByOrderByNomeAsc();

  List<Categoria> findByNomeContainingIgnoreCaseOrderByNomeAsc(String trecho);

  boolean existsByNomeIgnoreCase(String nome);

  boolean existsByNomeIgnoreCaseAndIdNot(String nome, Long id);
}
