package br.com.condominio.financeiro.relatorio;

import java.math.BigDecimal;
import java.time.YearMonth;

/** Total previsto x realizado consolidado por mês (FIN-063). */
public record ResumoMesPrevistoRealizado(
    YearMonth mes,
    BigDecimal previsto,
    BigDecimal realizado,
    BigDecimal diferenca,
    BigDecimal percentualRealizado,
    boolean acimaDoPrevisto) {}
