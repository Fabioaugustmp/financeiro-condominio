package br.com.condominio.financeiro.alerta;

import br.com.condominio.financeiro.despesa.Despesa;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Regra A02: nota fiscal com mais de 180 dias em pagamento à vista ({@code total_parcelas == 1})
 * (ESPECIFICACAO, seção 3).
 */
@Component
@Order(2)
public class RegraA02NfAntigaAVista implements RegraAlerta {

  static final long LIMITE_DIAS = 180;
  private static final DateTimeFormatter DATA_BR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

  @Override
  public String codigo() {
    return "A02";
  }

  @Override
  public List<AlertaDetectado> avaliar(Despesa despesa) {
    if (despesa.getTotalParcelas() != 1 || despesa.getNfData() == null) {
      return List.of();
    }
    LocalDate referencia =
        despesa.getDataPagamento() != null
            ? despesa.getDataPagamento()
            : despesa.getDataLancamento();
    if (referencia == null) {
      return List.of();
    }
    long dias = ChronoUnit.DAYS.between(despesa.getNfData(), referencia);
    if (dias <= LIMITE_DIAS) {
      return List.of();
    }
    return List.of(
        new AlertaDetectado(
            codigo(),
            "Nota fiscal emitida há "
                + dias
                + " dias em pagamento à vista (NF de "
                + DATA_BR.format(despesa.getNfData())
                + "). Confira se se trata de parcela de contrato ou pagamento atrasado."));
  }
}
