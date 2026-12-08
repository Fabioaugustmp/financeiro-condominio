package br.com.condominio.financeiro.extrato;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ImportacaoExtratoRepository extends JpaRepository<ImportacaoExtrato, Long> {

  @Query(
      """
      SELECT i FROM ImportacaoExtrato i
      JOIN FETCH i.conta
      ORDER BY i.importadoEm DESC, i.id DESC
      """)
  List<ImportacaoExtrato> findTodasRecentes();
}
