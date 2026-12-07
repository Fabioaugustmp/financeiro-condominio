package br.com.condominio.financeiro.alerta;

import br.com.condominio.financeiro.despesa.Despesa;
import java.util.List;

/**
 * Regra de alerta (A01–A10, ESPECIFICACAO seção 3). Avalia uma despesa e devolve os alertas
 * encontrados, sem impedir o salvamento e sem gravar no banco.
 */
public interface RegraAlerta {

  /** Código da regra, por exemplo {@code A01}. */
  String codigo();

  /** Devolve os alertas detectados para a despesa (lista vazia se não houver alerta). */
  List<AlertaDetectado> avaliar(Despesa despesa);
}
