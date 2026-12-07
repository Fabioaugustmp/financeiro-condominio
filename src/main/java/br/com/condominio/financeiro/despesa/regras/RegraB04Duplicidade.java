package br.com.condominio.financeiro.despesa.regras;

import br.com.condominio.financeiro.despesa.DespesaRepository;
import br.com.condominio.financeiro.despesa.StatusDespesa;
import java.util.List;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Regra B04: a mesma combinação fornecedor + NF + parcela + competência não pode existir em outra
 * despesa não cancelada (ESPECIFICACAO, seção 3).
 */
@Component
@Order(4)
public class RegraB04Duplicidade implements RegraBloqueio {

  private final DespesaRepository despesas;

  public RegraB04Duplicidade(DespesaRepository despesas) {
    this.despesas = despesas;
  }

  @Override
  public String codigo() {
    return "B04";
  }

  @Override
  public List<ViolacaoRegra> avaliar(ContextoDespesa contexto) {
    if (contexto.fornecedor() == null
        || contexto.fornecedor().getId() == null
        || contexto.competencia() == null
        || contexto.nfNumero() == null
        || contexto.nfNumero().isBlank()) {
      return List.of();
    }
    String nf = contexto.nfNumero().trim();
    Long fornecedorId = contexto.fornecedor().getId();
    boolean existe =
        contexto.despesaId() == null
            ? despesas.existsByFornecedorIdAndNfNumeroAndParcelaAndCompetenciaAndStatusNot(
                fornecedorId,
                nf,
                contexto.parcela(),
                contexto.competencia(),
                StatusDespesa.CANCELADA)
            : despesas.existsByFornecedorIdAndNfNumeroAndParcelaAndCompetenciaAndStatusNotAndIdNot(
                fornecedorId,
                nf,
                contexto.parcela(),
                contexto.competencia(),
                StatusDespesa.CANCELADA,
                contexto.despesaId());
    if (!existe) {
      return List.of();
    }
    return List.of(
        new ViolacaoRegra(
            codigo(),
            "nfNumero",
            "Esta NF já foi lançada para este fornecedor nesta parcela. Confira a despesa já lançada antes de salvar."));
  }
}
