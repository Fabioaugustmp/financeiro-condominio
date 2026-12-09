package br.com.condominio.financeiro.aprovacao;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AprovacaoRepository extends JpaRepository<Aprovacao, Long> {

  @Query(
      """
      SELECT a FROM Aprovacao a
      JOIN FETCH a.usuario
      WHERE a.despesa.id = :despesaId
      ORDER BY a.dataHora ASC, a.id ASC
      """)
  List<Aprovacao> findDetalhadasPorDespesa(@Param("despesaId") Long despesaId);

  @Query(
      """
      SELECT a FROM Aprovacao a
      JOIN FETCH a.usuario
      WHERE a.despesa.id IN :despesaIds
      ORDER BY a.dataHora ASC, a.id ASC
      """)
  List<Aprovacao> findDetalhadasPorDespesas(@Param("despesaIds") List<Long> despesaIds);

  boolean existsByDespesaIdAndUsuarioIdAndDecisao(
      Long despesaId, Long usuarioId, DecisaoAprovacao decisao);

  @Query(
      """
      SELECT MAX(a.dataHora) FROM Aprovacao a
      WHERE a.despesa.id = :despesaId
        AND a.decisao = br.com.condominio.financeiro.aprovacao.DecisaoAprovacao.APROVADA
      """)
  Optional<OffsetDateTime> findUltimaDataAprovacao(@Param("despesaId") Long despesaId);
}
