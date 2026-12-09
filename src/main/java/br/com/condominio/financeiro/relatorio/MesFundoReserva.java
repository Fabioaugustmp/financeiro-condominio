package br.com.condominio.financeiro.relatorio;

import java.math.BigDecimal;
import java.time.YearMonth;

/** Resumo mensal do relatório de fundo de reserva (FIN-064). */
public record MesFundoReserva(
    YearMonth mes,
    BigDecimal pagoFundoReserva,
    BigDecimal aplicacoes,
    BigDecimal resgates,
    BigDecimal tarifasResgate) {}
