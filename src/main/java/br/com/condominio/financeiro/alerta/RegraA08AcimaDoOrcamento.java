package br.com.condominio.financeiro.alerta;

import br.com.condominio.financeiro.cadastro.orcamento.Orcamento;
import br.com.condominio.financeiro.cadastro.orcamento.OrcamentoRepository;
import br.com.condominio.financeiro.comum.Formatadores;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Regra A08: gasto acumulado da categoria no mês acima do orçamento previsto (FIN-061). */
@Component
@Order(8)
public class RegraA08AcimaDoOrcamento implements RegraAlerta {

  private final OrcamentoRepository orcamentos;
  private final DespesaRepository despesas;
  private final Formatadores fmt;

  public RegraA08AcimaDoOrcamento(
      OrcamentoRepository orcamentos, DespesaRepository despesas, Formatadores fmt) {
    this.orcamentos = orcamentos;
    this.despesas = despesas;
    this.fmt = fmt;
  }

  @Override
  public String codigo() {
    return "A08";
  }

  @Override
  public List<AlertaDetectado> avaliar(Despesa despesa) {
    LocalDate competencia = despesa.getCompetencia();
    Optional<Orcamento> previstoOpt =
        orcamentos.findByAnoAndCategoriaIdAndMes(
            competencia.getYear(), despesa.getCategoria().getId(), competencia.getMonthValue());
    if (previstoOpt.isEmpty()) {
      return List.of();
    }
    BigDecimal previsto = previstoOpt.get().getValorPrevisto();
    BigDecimal realizado =
        despesas.somarValorTotalAtivoPorCategoriaECompetencia(
            despesa.getCategoria().getId(), competencia);
    if (realizado.compareTo(previsto) <= 0) {
      return List.of();
    }
    return List.of(
        new AlertaDetectado(
            codigo(),
            "Categoria \""
                + despesa.getCategoria().getNome()
                + "\" ultrapassou o orçamento de "
                + fmt.competencia(competencia)
                + ": realizado "
                + fmt.dinheiro(realizado)
                + " para previsto "
                + fmt.dinheiro(previsto)
                + "."));
  }
}
