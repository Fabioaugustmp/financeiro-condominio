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

  public boolean podeCancelar() {
    return despesa.getStatus() == StatusDespesa.LANCADA
        || despesa.getStatus() == StatusDespesa.RECUSADA;
  }
}
