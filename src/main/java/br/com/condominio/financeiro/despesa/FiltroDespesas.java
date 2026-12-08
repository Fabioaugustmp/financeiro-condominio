package br.com.condominio.financeiro.despesa;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;

/** Filtros e ordenação da listagem de despesas (FIN-031). */
public record FiltroDespesas(
    String mes,
    Long fornecedorId,
    Long categoriaId,
    StatusDespesa status,
    OrigemRecurso origem,
    boolean comAlerta,
    String ordenar) {

  public LocalDate competencia() {
    if (mes == null || mes.isBlank()) {
      return null;
    }
    try {
      return YearMonth.parse(mes.trim()).atDay(1);
    } catch (DateTimeParseException e) {
      return null;
    }
  }

  public String ordenarEfetivo() {
    if (ordenar == null || ordenar.isBlank()) {
      return "data_desc";
    }
    return ordenar;
  }
}
