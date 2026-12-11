package br.com.condominio.financeiro.cadastro.fornecedor;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface FornecedorRepository
    extends JpaRepository<Fornecedor, Long>, JpaSpecificationExecutor<Fornecedor> {

  List<Fornecedor> findAllByOrderByNomeAsc();

  List<Fornecedor> findByNomeContainingIgnoreCaseOrderByNomeAsc(String trecho);

  List<Fornecedor> findByDocumentoIsNullOrderByNomeAsc();

  List<Fornecedor> findByDocumentoIsNullAndNomeContainingIgnoreCaseOrderByNomeAsc(String trecho);

  Optional<Fornecedor> findByNomeIgnoreCase(String nome);

  boolean existsByNomeIgnoreCase(String nome);

  boolean existsByNomeIgnoreCaseAndIdNot(String nome, Long id);
}
