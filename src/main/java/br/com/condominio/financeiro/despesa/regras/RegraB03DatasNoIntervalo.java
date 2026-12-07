package br.com.condominio.financeiro.despesa.regras;

import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Regra B03: todas as datas da despesa devem ficar entre 01/01/2020 e hoje + 365 dias. */
@Component
@Order(3)
public class RegraB03DatasNoIntervalo implements RegraBloqueio {

  static final LocalDate DATA_MINIMA = LocalDate.of(2020, 1, 1);
  private static final DateTimeFormatter DATA_BR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

  private final Clock clock;

  public RegraB03DatasNoIntervalo(Clock clock) {
    this.clock = clock;
  }

  @Override
  public String codigo() {
    return "B03";
  }

  @Override
  public List<ViolacaoRegra> avaliar(ContextoDespesa contexto) {
    LocalDate maxima = LocalDate.now(clock).plusDays(365);
    List<ViolacaoRegra> violacoes = new ArrayList<>();
    verificar(violacoes, "dataLancamento", "Data de lançamento", contexto.dataLancamento(), maxima);
    verificar(violacoes, "competencia", "Competência", contexto.competencia(), maxima);
    verificar(violacoes, "nfData", "Data da nota fiscal", contexto.nfData(), maxima);
    verificar(violacoes, "vencimento", "Vencimento", contexto.vencimento(), maxima);
    verificar(violacoes, "dataPagamento", "Data de pagamento", contexto.dataPagamento(), maxima);
    return violacoes;
  }

  private void verificar(
      List<ViolacaoRegra> violacoes,
      String campo,
      String rotulo,
      LocalDate data,
      LocalDate maxima) {
    if (data == null) {
      return;
    }
    if (data.isBefore(DATA_MINIMA) || data.isAfter(maxima)) {
      violacoes.add(
          new ViolacaoRegra(
              codigo(),
              campo,
              rotulo
                  + " fora do intervalo aceito (01/01/2020 até "
                  + DATA_BR.format(maxima)
                  + "). Confira o ano digitado."));
    }
  }
}
