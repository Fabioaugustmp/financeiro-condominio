package br.com.condominio.financeiro.fechamento;

import java.time.YearMonth;
import java.util.List;

/** Resultado completo da avaliação de pré-condições de fechamento de um mês (FIN-055). */
public record ChecklistFechamento(
    YearMonth mes, List<ItemChecklistFechamento> itens, List<SaldoContaFechamento> saldos) {

  public boolean prontoParaFechar() {
    return !itens.isEmpty() && itens.stream().allMatch(ItemChecklistFechamento::isOk);
  }

  public ItemChecklistFechamento item(String codigo) {
    return itens.stream()
        .filter(i -> codigo.equals(i.codigo()))
        .findFirst()
        .orElseThrow(() -> new IllegalArgumentException("Pré-condição desconhecida: " + codigo));
  }
}
