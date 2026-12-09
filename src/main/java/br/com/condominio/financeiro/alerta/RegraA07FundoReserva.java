package br.com.condominio.financeiro.alerta;

import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.OrigemRecurso;
import java.util.List;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Regra A07: despesa com origem {@code FUNDO_RESERVA} sempre gera alerta (FIN-061). */
@Component
@Order(7)
public class RegraA07FundoReserva implements RegraAlerta {

  @Override
  public String codigo() {
    return "A07";
  }

  @Override
  public List<AlertaDetectado> avaliar(Despesa despesa) {
    if (despesa.getOrigemRecurso() != OrigemRecurso.FUNDO_RESERVA) {
      return List.of();
    }
    return List.of(
        new AlertaDetectado(
            codigo(),
            "Despesa utiliza o Fundo de Reserva. Síndico e revisor precisam conferir o enquadramento."));
  }
}
