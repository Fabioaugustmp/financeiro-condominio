package br.com.condominio.financeiro.despesa.regras;

import br.com.condominio.financeiro.despesa.DespesaService;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Regra B02: {@code valor_total} precisa ser exatamente a soma do valor líquido com o ISS e os
 * impostos federais retidos (calculado pelo sistema, nunca digitado).
 */
@Component
@Order(2)
public class RegraB02ValorTotalCalculado implements RegraBloqueio {

  @Override
  public String codigo() {
    return "B02";
  }

  @Override
  public List<ViolacaoRegra> avaliar(ContextoDespesa contexto) {
    BigDecimal esperado =
        DespesaService.calcularValorTotal(
            contexto.valorLiquido(), contexto.issRetido(), contexto.federalRetido());
    if (contexto.valorTotal() == null || contexto.valorTotal().compareTo(esperado) != 0) {
      return List.of(
          new ViolacaoRegra(
              codigo(),
              "valorTotal",
              "O valor total deve ser igual ao líquido somado às retenções. Recalcule antes de salvar."));
    }
    return List.of();
  }
}
