package br.com.condominio.financeiro.despesa.regras;

import br.com.condominio.financeiro.cadastro.contrato.Contrato;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Regra B11: despesa ligada a contrato cujo valor difere em mais de 1% do {@code
 * valor_mensal_referencia} do contrato exige {@code justificativa_valor} (ESPECIFICACAO, seção 3).
 */
@Component
@Order(11)
public class RegraB11JustificativaDiferencaContrato implements RegraBloqueio {

  private static final BigDecimal UM_POR_CENTO = new BigDecimal("0.01");

  @Override
  public String codigo() {
    return "B11";
  }

  @Override
  public List<ViolacaoRegra> avaliar(ContextoDespesa contexto) {
    Contrato contrato = contexto.contrato();
    if (contrato == null
        || contrato.getValorMensalReferencia() == null
        || contrato.getValorMensalReferencia().signum() <= 0) {
      return List.of();
    }
    BigDecimal valor =
        contexto.valorTotal() != null ? contexto.valorTotal() : contexto.valorLiquido();
    if (valor == null) {
      return List.of();
    }
    BigDecimal referencia = contrato.getValorMensalReferencia();
    BigDecimal diferenca = valor.subtract(referencia).abs();
    BigDecimal tolerancia = referencia.multiply(UM_POR_CENTO);
    if (diferenca.compareTo(tolerancia) <= 0) {
      return List.of();
    }
    if (contexto.justificativaValor() != null && !contexto.justificativaValor().isBlank()) {
      return List.of();
    }
    return List.of(
        new ViolacaoRegra(
            codigo(),
            "justificativaValor",
            "O valor da despesa difere mais de 1% do valor de referência do contrato. Informe a justificativa antes de salvar."));
  }
}
