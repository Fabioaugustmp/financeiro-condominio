package br.com.condominio.financeiro.extrato;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Lançamento individual extraído de um bloco {@code STMTTRN} do extrato OFX (FIN-049). */
public record OfxTransacao(
    String fitid, LocalDate data, BigDecimal valor, String nome, String memo) {

  public boolean isSaida() {
    return valor.signum() < 0;
  }

  public boolean isEntrada() {
    return valor.signum() > 0;
  }

  public BigDecimal valorAbsoluto() {
    return valor.abs();
  }

  /** Combina {@code NAME} e {@code MEMO} sem duplicar textos idênticos. */
  public String descricaoCombinada() {
    String n = nome == null ? "" : nome.trim();
    String m = memo == null ? "" : memo.trim();
    if (n.isEmpty()) {
      return m;
    }
    if (m.isEmpty() || n.equalsIgnoreCase(m)) {
      return n;
    }
    return n + " - " + m;
  }
}
