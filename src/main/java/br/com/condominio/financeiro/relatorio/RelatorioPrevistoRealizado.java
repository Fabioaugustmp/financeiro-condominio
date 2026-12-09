package br.com.condominio.financeiro.relatorio;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

/** Resultado completo do relatório Previsto x realizado para um período (FIN-063). */
public record RelatorioPrevistoRealizado(
    YearMonth inicio,
    YearMonth fim,
    List<YearMonth> meses,
    List<LinhaPrevistoRealizado> linhasPorCategoria,
    List<ResumoMesPrevistoRealizado> totaisPorMes,
    BigDecimal totalPrevisto,
    BigDecimal totalRealizado,
    BigDecimal totalDiferenca,
    BigDecimal totalPercentualRealizado) {}
