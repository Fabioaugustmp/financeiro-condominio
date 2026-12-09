package br.com.condominio.financeiro.fechamento;

import java.math.BigDecimal;

/** Comparação entre saldo calculado pelo sistema e saldo final do extrato bancário por conta. */
public record SaldoContaFechamento(
    Long contaId,
    String contaNome,
    BigDecimal saldoCalculado,
    BigDecimal saldoExtrato,
    BigDecimal diferenca) {

  public boolean confere() {
    return saldoExtrato != null && diferenca != null && diferenca.compareTo(BigDecimal.ZERO) == 0;
  }
}
