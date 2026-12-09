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
    boolean ehEstorno = contexto.anterior() != null && contexto.anterior().isEstorno();
    int sinal = ehEstorno ? -1 : 1;
    if (liquido == null || liquido.signum() * sinal <= 0) {
      String msg =
          ehEstorno
              ? "Estorno precisa ter valor líquido negativo."
              : "Informe um valor líquido maior que zero.";
      violacoes.add(new ViolacaoRegra(codigo(), "valorLiquido", msg));
    }
    if (contexto.issRetido() != null && contexto.issRetido().signum() * sinal < 0) {
      violacoes.add(new ViolacaoRegra(codigo(), "issRetido", "O ISS retido tem sinal inválido."));
    }
    if (contexto.federalRetido() != null && contexto.federalRetido().signum() * sinal < 0) {
      violacoes.add(
          new ViolacaoRegra(
              codigo(), "federalRetido", "O imposto federal retido tem sinal inválido."));
    }
    return violacoes;
  }
}
