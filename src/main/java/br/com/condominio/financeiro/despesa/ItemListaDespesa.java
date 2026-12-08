package br.com.condominio.financeiro.despesa;

/** Uma linha da listagem de despesas com resumo de alertas (sem N+1). */
public record ItemListaDespesa(Despesa despesa, long totalAlertas, String primeiroAlerta) {

  public boolean temAlerta() {
    return totalAlertas > 0;
  }
}
