package br.com.condominio.financeiro.despesa.regras;

import java.util.ArrayList;
import java.util.List;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Regra B05: {@code parcela} deve ficar entre 1 e {@code total_parcelas} (que é no mínimo 1). */
@Component
@Order(5)
public class RegraB05ParcelaNoIntervalo implements RegraBloqueio {

  @Override
  public String codigo() {
    return "B05";
  }

  @Override
  public List<ViolacaoRegra> avaliar(ContextoDespesa contexto) {
    List<ViolacaoRegra> violacoes = new ArrayList<>();
    if (contexto.totalParcelas() < 1) {
      violacoes.add(
          new ViolacaoRegra(
              codigo(), "totalParcelas", "O total de parcelas deve ser pelo menos 1."));
    }
    if (contexto.parcela() < 1
        || (contexto.totalParcelas() >= 1 && contexto.parcela() > contexto.totalParcelas())) {
      violacoes.add(
          new ViolacaoRegra(
              codigo(),
              "parcela",
              "A parcela deve ficar entre 1 e " + Math.max(1, contexto.totalParcelas()) + "."));
    }
    return violacoes;
  }
}
