package br.com.condominio.financeiro.relatorio;

import java.math.BigDecimal;
import java.time.YearMonth;

/** Valor previsto x realizado de uma categoria em um mês específico (FIN-063). */
public record CelulaMesPrevistoRealizado(
    YearMonth mes,
    BigDecimal previsto,
    BigDecimal realizado,
    BigDecimal diferenca,
    BigDecimal percentualRealizado,
    boolean acimaDoPrevisto) {}
