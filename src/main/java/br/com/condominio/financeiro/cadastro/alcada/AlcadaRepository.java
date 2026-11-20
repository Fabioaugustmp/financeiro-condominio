package br.com.condominio.financeiro.cadastro.alcada;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AlcadaRepository extends JpaRepository<Alcada, Long> {

  List<Alcada> findAllByOrderByVigenteDesdeDesc();

  Optional<Alcada> findFirstByOrderByVigenteDesdeDesc();
}
