package br.com.condominio.financeiro.despesa;

import br.com.condominio.financeiro.alerta.Alerta;
import java.util.List;

/** Dados completos da ficha de uma despesa (FIN-032). */
public record FichaDespesa(
    Despesa despesa,
    List<Comprovante> comprovantes,
    List<Alerta> alertas,
    List<HistoricoDespesa> historico) {

  public boolean temAchadosMigracao() {
    return despesa.getAchadosMigracao() != null && !despesa.getAchadosMigracao().isBlank();
  }

  public boolean temDiferencaPlanilhaAntiga() {
    return despesa.getValorTotalPlanilhaAntiga() != null
        && despesa.getValorTotalPlanilhaAntiga().compareTo(despesa.getValorTotal()) != 0;
  }

  /** Alertas ainda sem resposta, mostrados na faixa do topo da ficha (FIN-094). */
  public List<Alerta> alertasSemResposta() {
    return alertas.stream().filter(a -> !a.isRespondido()).toList();
  }

  /** Alertas já respondidos, mostrados com a resposta abaixo dos detalhes. */
  public List<Alerta> alertasRespondidos() {
    return alertas.stream().filter(Alerta::isRespondido).toList();
  }

  public boolean podeCancelar() {
    return despesa.getStatus() == StatusDespesa.LANCADA
        || despesa.getStatus() == StatusDespesa.RECUSADA;
  }
}
