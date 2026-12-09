package br.com.condominio.financeiro.cadastro.contrato;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ContratoRepository extends JpaRepository<Contrato, Long> {

  List<Contrato> findAllByOrderByObjetoAsc();

  List<Contrato> findByFornecedorIdAndCategoriaId(Long fornecedorId, Long categoriaId);

  List<Contrato> findByFornecedorIdAndSituacaoOrderByObjetoAsc(
      Long fornecedorId, SituacaoContrato situacao);

  List<Contrato> findBySituacaoOrderByObjetoAsc(SituacaoContrato situacao);

  @Query(
      """
      SELECT c FROM Contrato c
      JOIN FETCH c.fornecedor
      WHERE c.situacao = br.com.condominio.financeiro.cadastro.contrato.SituacaoContrato.VIGENTE
        AND c.parcelasTotais IS NOT NULL
      ORDER BY c.objeto ASC
      """)
  List<Contrato> findVigentesComParcelas();

  boolean existsByFornecedorIdAndObjetoIgnoreCase(Long fornecedorId, String objeto);
}
