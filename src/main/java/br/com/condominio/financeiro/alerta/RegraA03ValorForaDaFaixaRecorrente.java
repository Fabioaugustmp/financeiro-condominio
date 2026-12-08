package br.com.condominio.financeiro.alerta;

import br.com.condominio.financeiro.comum.Formatadores;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaRepository;
import br.com.condominio.financeiro.despesa.StatusDespesa;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Regra A03: valor da despesa recorrente (mesmo fornecedor e categoria) fora da faixa média ± 2
 * desvios padrão dos últimos 12 meses, com mínimo de 6 ocorrências anteriores (ESPECIFICACAO, seção
 * 3).
 */
@Component
@Order(3)
public class RegraA03ValorForaDaFaixaRecorrente implements RegraAlerta {

  static final int MINIMO_OCORRENCIAS = 6;
  private static final List<StatusDespesa> STATUS_IGNORADOS =
      List.of(StatusDespesa.CANCELADA, StatusDespesa.RECUSADA, StatusDespesa.RASCUNHO);
  private static final BigDecimal TOLERANCIA_SERIE_CONSTANTE = new BigDecimal("0.01");

  private final DespesaRepository despesas;
  private final Formatadores fmt;

  public RegraA03ValorForaDaFaixaRecorrente(DespesaRepository despesas, Formatadores fmt) {
    this.despesas = despesas;
    this.fmt = fmt;
  }

  @Override
  public String codigo() {
    return "A03";
  }

  @Override
  public List<AlertaDetectado> avaliar(Despesa despesa) {
    if (despesa.getFornecedor() == null
        || despesa.getFornecedor().getId() == null
        || despesa.getCategoria() == null
        || despesa.getCategoria().getId() == null
        || despesa.getCompetencia() == null
        || despesa.getValorTotal() == null) {
      return List.of();
    }
    LocalDate fim = despesa.getCompetencia();
    LocalDate inicio = fim.minusMonths(12);
    List<BigDecimal> historico =
        despesas.findValoresRecorrentes(
            despesa.getFornecedor().getId(),
            despesa.getCategoria().getId(),
            inicio,
            fim,
            STATUS_IGNORADOS,
            despesa.getId());
    if (historico.size() < MINIMO_OCORRENCIAS) {
      return List.of();
    }

    BigDecimal soma = BigDecimal.ZERO;
    for (BigDecimal v : historico) {
      soma = soma.add(v);
    }
    BigDecimal media = soma.divide(BigDecimal.valueOf(historico.size()), MathContext.DECIMAL64);

    BigDecimal somaQuadrados = BigDecimal.ZERO;
    for (BigDecimal v : historico) {
      BigDecimal diff = v.subtract(media);
      somaQuadrados = somaQuadrados.add(diff.multiply(diff));
    }
    BigDecimal variancia =
        somaQuadrados.divide(BigDecimal.valueOf(historico.size()), MathContext.DECIMAL64);
    BigDecimal desvio = BigDecimal.valueOf(Math.sqrt(variancia.doubleValue()));
    BigDecimal margem = desvio.multiply(BigDecimal.valueOf(2));
    BigDecimal diferenca = despesa.getValorTotal().subtract(media).abs();

    boolean foraDaFaixa =
        desvio.signum() == 0
            ? diferenca.compareTo(TOLERANCIA_SERIE_CONSTANTE) > 0
            : diferenca.compareTo(margem) > 0;
    if (!foraDaFaixa) {
      return List.of();
    }
    BigDecimal mediaFormatada = media.setScale(2, RoundingMode.HALF_EVEN);
    return List.of(
        new AlertaDetectado(
            codigo(),
            "Valor ("
                + fmt.dinheiro(despesa.getValorTotal())
                + ") fora da faixa habitual dos últimos 12 meses para este fornecedor e categoria (média de "
                + fmt.dinheiro(mediaFormatada)
                + "). Confira se houve reajuste ou erro de digitação."));
  }
}
