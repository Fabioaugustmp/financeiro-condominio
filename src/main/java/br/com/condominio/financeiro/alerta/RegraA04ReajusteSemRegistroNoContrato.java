package br.com.condominio.financeiro.alerta;

import br.com.condominio.financeiro.cadastro.contrato.Contrato;
import br.com.condominio.financeiro.comum.Formatadores;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaRepository;
import br.com.condominio.financeiro.despesa.StatusDespesa;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Regra A04: valor mensal do contrato subiu sem registro de reajuste (índice e data-base ausentes)
 * ou fora do mês da data-base cadastrada (ESPECIFICACAO, seção 3; ACHADOS.md).
 */
@Component
@Order(4)
public class RegraA04ReajusteSemRegistroNoContrato implements RegraAlerta {

  private static final List<StatusDespesa> STATUS_IGNORADOS =
      List.of(StatusDespesa.CANCELADA, StatusDespesa.RECUSADA, StatusDespesa.RASCUNHO);
  private static final BigDecimal TOLERANCIA_PERCENTUAL = new BigDecimal("0.01");

  private final DespesaRepository despesas;
  private final Formatadores fmt;

  public RegraA04ReajusteSemRegistroNoContrato(DespesaRepository despesas, Formatadores fmt) {
    this.despesas = despesas;
    this.fmt = fmt;
  }

  @Override
  public String codigo() {
    return "A04";
  }

  @Override
  public List<AlertaDetectado> avaliar(Despesa despesa) {
    Contrato contrato = despesa.getContrato();
    if (contrato == null
        || contrato.getId() == null
        || contrato.isPagamentoEmPartes()
        || despesa.getCompetencia() == null
        || despesa.getValorTotal() == null) {
      return List.of();
    }
    BigDecimal baseAnterior = valorBaseParaComparacao(despesa, contrato);
    if (baseAnterior == null || baseAnterior.signum() <= 0) {
      return List.of();
    }
    BigDecimal aumento = despesa.getValorTotal().subtract(baseAnterior);
    BigDecimal minimoAumento = baseAnterior.multiply(TOLERANCIA_PERCENTUAL);
    if (aumento.compareTo(minimoAumento) <= 0) {
      return List.of();
    }

    BigDecimal percentual =
        aumento.multiply(BigDecimal.valueOf(100)).divide(baseAnterior, 1, RoundingMode.HALF_EVEN);
    boolean temReajusteRegistrado =
        contrato.getIndiceReajuste() != null
            && !contrato.getIndiceReajuste().isBlank()
            && contrato.getDataBaseReajuste() != null;

    if (!temReajusteRegistrado) {
      return List.of(
          new AlertaDetectado(
              codigo(),
              "O valor mensal do contrato subiu de "
                  + fmt.dinheiro(baseAnterior)
                  + " para "
                  + fmt.dinheiro(despesa.getValorTotal())
                  + " (+"
                  + percentual
                  + "%) sem reajuste registrado no contrato. Atualize o índice e a data-base ou justifique o aumento."));
    }

    int mesDataBase = contrato.getDataBaseReajuste().getMonthValue();
    if (despesa.getCompetencia().getMonthValue() != mesDataBase) {
      return List.of(
          new AlertaDetectado(
              codigo(),
              "O valor mensal do contrato subiu de "
                  + fmt.dinheiro(baseAnterior)
                  + " para "
                  + fmt.dinheiro(despesa.getValorTotal())
                  + " (+"
                  + percentual
                  + "%) fora da data-base de reajuste ("
                  + fmt.nomeMes(mesDataBase)
                  + "). Confira o aditivo ou o cadastro do contrato."));
    }
    return List.of();
  }

  private BigDecimal valorBaseParaComparacao(Despesa despesa, Contrato contrato) {
    List<Despesa> anteriores =
        despesas.findAnterioresDoContrato(
            contrato.getId(), despesa.getCompetencia(), STATUS_IGNORADOS, despesa.getId());
    if (!anteriores.isEmpty()) {
      return anteriores.get(0).getValorTotal();
    }
    return contrato.getValorMensalReferencia();
  }
}
