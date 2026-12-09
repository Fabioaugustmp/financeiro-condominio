package br.com.condominio.financeiro.relatorio;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

/** Resultado completo do relatório Fundo de reserva (FIN-064). */
public record RelatorioFundoReserva(
    YearMonth inicio,
    YearMonth fim,
    BigDecimal totalPagoFundoReserva,
    BigDecimal totalAplicacoes,
    BigDecimal totalResgates,
    BigDecimal totalTarifasResgate,
    BigDecimal totalBrutoResgates,
    List<MesFundoReserva> porMes,
    List<MovimentoFundoReserva> movimentacoes,
    List<DespesaFundoReserva> despesasPagas) {}
