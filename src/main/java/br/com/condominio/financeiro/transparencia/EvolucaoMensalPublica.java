package br.com.condominio.financeiro.transparencia;

import java.math.BigDecimal;
import java.time.YearMonth;

/** Evolução mensal dos gastos totais e do fundo de reserva no painel público (FIN-067). */
public record EvolucaoMensalPublica(
    YearMonth mes, BigDecimal totalPago, BigDecimal pagoFundoReserva) {}
