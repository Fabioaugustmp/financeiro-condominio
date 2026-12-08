package br.com.condominio.financeiro.alerta;

import br.com.condominio.financeiro.despesa.Despesa;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Regra A01: nota fiscal emitida mais de 7 dias depois do pagamento (ESPECIFICACAO, seção 3). */
@Component
@Order(1)
public class RegraA01NfDepoisDoPagamento implements RegraAlerta {

  static final long LIMITE_DIAS = 7;
  private static final DateTimeFormatter DATA_BR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

  @Override
  public String codigo() {
    return "A01";
  }

  @Override
  public List<AlertaDetectado> avaliar(Despesa despesa) {
    if (despesa.getNfData() == null || despesa.getDataPagamento() == null) {
      return List.of();
    }
    long dias = ChronoUnit.DAYS.between(despesa.getDataPagamento(), despesa.getNfData());
    if (dias <= LIMITE_DIAS) {
      return List.of();
    }
    return List.of(
        new AlertaDetectado(
            codigo(),
            "Nota fiscal emitida "
                + dias
                + " dias depois do pagamento (NF de "
                + DATA_BR.format(despesa.getNfData())
                + ", pago em "
                + DATA_BR.format(despesa.getDataPagamento())
                + "). Confira as datas ou registre a justificativa."));
  }
}
