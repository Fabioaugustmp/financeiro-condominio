package br.com.condominio.financeiro.despesa.regras;

import br.com.condominio.financeiro.fechamento.FechamentoRepository;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Regra B09: nenhuma despesa de mês fechado pode ser criada nem editada; correções viram estorno no
 * mês aberto (FIN-057).
 */
@Component
@Order(9)
public class RegraB09MesFechado implements RegraBloqueio {

  private final FechamentoRepository fechamentos;

  public RegraB09MesFechado(FechamentoRepository fechamentos) {
    this.fechamentos = fechamentos;
  }

  @Override
  public String codigo() {
    return "B09";
  }

  @Override
  public List<ViolacaoRegra> avaliar(ContextoDespesa contexto) {
    List<ViolacaoRegra> violacoes = new ArrayList<>();
    LocalDate compAnterior =
        contexto.anterior() == null ? null : contexto.anterior().getCompetencia();
    if (estaFechado(compAnterior)) {
      violacoes.add(
          new ViolacaoRegra(
              codigo(),
              "competencia",
              "Este mês já foi fechado e não pode ser alterado. Faça um estorno no mês aberto."));
      return violacoes;
    }
    if (estaFechado(contexto.competencia())) {
      violacoes.add(
          new ViolacaoRegra(
              codigo(),
              "competencia",
              "A competência informada pertence a um mês já fechado. Lance no mês aberto."));
    }
    if (estaFechado(contexto.dataPagamento())) {
      violacoes.add(
          new ViolacaoRegra(
              codigo(),
              "dataPagamento",
              "A data de pagamento pertence a um mês já fechado. Não é possível registrar pagamento nesse mês."));
    }
    return violacoes;
  }

  private boolean estaFechado(LocalDate data) {
    return data != null && fechamentos.existsByMes(data.withDayOfMonth(1));
  }
}
