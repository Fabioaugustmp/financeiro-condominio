package br.com.condominio.financeiro.transparencia;

import java.math.BigDecimal;

/** Saldo de uma conta exibido no painel público (sem agência ou número da conta) (FIN-067). */
public record SaldoPublico(String contaNome, BigDecimal saldo, boolean fundoReserva) {}
