package br.com.condominio.financeiro.extrato;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ImportacaoExtratoRepository
    extends JpaRepository<ImportacaoExtrato, Long>, JpaSpecificationExecutor<ImportacaoExtrato> {

  @Query(
      """
      SELECT i FROM ImportacaoExtrato i
      JOIN FETCH i.conta
      ORDER BY i.importadoEm DESC, i.id DESC
      """)
  List<ImportacaoExtrato> findTodasRecentes();

  @Query(
      """
      SELECT i FROM ImportacaoExtrato i
      WHERE i.conta.id = :contaId
      ORDER BY i.importadoEm DESC, i.id DESC
      """)
  List<ImportacaoExtrato> findPorContaRecentes(@Param("contaId") Long contaId);
}
