package br.com.condominio.financeiro.alerta;

import br.com.condominio.financeiro.comum.Formatadores;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaRepository;
import br.com.condominio.financeiro.despesa.StatusDespesa;
import java.util.List;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Regra A06: mesmo fornecedor e categoria com duas despesas na mesma competência (exceto contratos
 * marcados com {@code pagamentoEmPartes}, como a obra da cobertura) (ESPECIFICACAO, seção 3).
 */
@Component
@Order(6)
public class RegraA06CompetenciaDuplicada implements RegraAlerta {

  private static final List<StatusDespesa> STATUS_IGNORADOS =
      List.of(StatusDespesa.CANCELADA, StatusDespesa.RECUSADA, StatusDespesa.RASCUNHO);

  private final DespesaRepository despesas;
  private final Formatadores fmt;

  public RegraA06CompetenciaDuplicada(DespesaRepository despesas, Formatadores fmt) {
    this.despesas = despesas;
    this.fmt = fmt;
  }

  @Override
  public String codigo() {
    return "A06";
  }

  @Override
  public List<AlertaDetectado> avaliar(Despesa despesa) {
    if (despesa.getContrato() != null && despesa.getContrato().isPagamentoEmPartes()) {
      return List.of();
    }
    if (despesa.getFornecedor() == null
        || despesa.getFornecedor().getId() == null
        || despesa.getCategoria() == null
        || despesa.getCategoria().getId() == null
        || despesa.getCompetencia() == null) {
      return List.of();
    }
    boolean existeOutra =
        despesas.existsOutraNaMesmaCompetencia(
            despesa.getFornecedor().getId(),
            despesa.getCategoria().getId(),
            despesa.getCompetencia(),
            STATUS_IGNORADOS,
            despesa.getId());
    if (!existeOutra) {
      return List.of();
    }
    return List.of(
        new AlertaDetectado(
            codigo(),
            "Já existe outra despesa deste fornecedor nesta categoria para a competência "
                + fmt.competencia(despesa.getCompetencia())
                + ". Confira se houve lançamento em duplicidade."));
  }
}
