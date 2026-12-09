package br.com.condominio.financeiro.relatorio;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Aplicação ou resgate da conta do fundo de reserva (FIN-064). */
public record MovimentoFundoReserva(
    LocalDate data,
    String codigo,
    String tipo,
    BigDecimal valor,
    BigDecimal tarifa,
    BigDecimal valorBruto,
    String motivo) {}
