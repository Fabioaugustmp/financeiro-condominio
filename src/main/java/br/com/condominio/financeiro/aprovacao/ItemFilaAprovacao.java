package br.com.condominio.financeiro.aprovacao;

import br.com.condominio.financeiro.alerta.Alerta;
import br.com.condominio.financeiro.despesa.Comprovante;
import br.com.condominio.financeiro.despesa.Despesa;
import java.util.List;

/** Item exibido na fila "A aprovar" com contador de alçada, alertas e comprovantes (FIN-041). */
public record ItemFilaAprovacao(
    Despesa despesa,
    int aprovacoesObtidas,
    int aprovacoesExigidas,
    boolean acimaDoLimite,
    boolean acimaLimiteAssembleia,
    List<Alerta> alertas,
    List<Comprovante> comprovantes) {

  public String contadorAprovacoes() {
    return aprovacoesObtidas + " de " + aprovacoesExigidas;
  }

  public boolean temAlerta() {
    return !alertas.isEmpty();
  }
}
