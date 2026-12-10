package br.com.condominio.financeiro.cadastro.categoria;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface CategoriaRepository
    extends JpaRepository<Categoria, Long>, JpaSpecificationExecutor<Categoria> {

  List<Categoria> findAllByOrderByNomeAsc();

  List<Categoria> findByNomeContainingIgnoreCaseOrderByNomeAsc(String trecho);

  Optional<Categoria> findByNomeIgnoreCase(String nome);

  boolean existsByNomeIgnoreCase(String nome);

  boolean existsByNomeIgnoreCaseAndIdNot(String nome, Long id);
}
