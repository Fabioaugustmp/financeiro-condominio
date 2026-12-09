package br.com.condominio.financeiro.relatorio;

import java.math.BigDecimal;
import java.util.List;

/** Linha consolidada de uma categoria no relatório Previsto x realizado (FIN-063). */
public record LinhaPrevistoRealizado(
    Long categoriaId,
    String categoriaNome,
    BigDecimal previsto,
    BigDecimal realizado,
    BigDecimal diferenca,
    BigDecimal percentualRealizado,
    boolean acimaDoPrevisto,
    List<CelulaMesPrevistoRealizado> meses) {}
