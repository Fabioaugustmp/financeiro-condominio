package br.com.condominio.financeiro.despesa.regras;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Regra B01: {@code valor_liquido} deve ser positivo (e retenções não podem ser negativas). */
@Component
@Order(1)
public class RegraB01ValorPositivo implements RegraBloqueio {

  @Override
  public String codigo() {
    return "B01";
  }

  @Override
  public List<ViolacaoRegra> avaliar(ContextoDespesa contexto) {
    List<ViolacaoRegra> violacoes = new ArrayList<>();
    BigDecimal liquido = contexto.valorLiquido();
    if (liquido == null || liquido.signum() <= 0) {
      violacoes.add(
          new ViolacaoRegra(codigo(), "valorLiquido", "Informe um valor líquido maior que zero."));
    }
    if (contexto.issRetido() != null && contexto.issRetido().signum() < 0) {
      violacoes.add(
          new ViolacaoRegra(codigo(), "issRetido", "O ISS retido não pode ser negativo."));
    }
    if (contexto.federalRetido() != null && contexto.federalRetido().signum() < 0) {
      violacoes.add(
          new ViolacaoRegra(
              codigo(), "federalRetido", "O imposto federal retido não pode ser negativo."));
    }
    return violacoes;
  }
}
