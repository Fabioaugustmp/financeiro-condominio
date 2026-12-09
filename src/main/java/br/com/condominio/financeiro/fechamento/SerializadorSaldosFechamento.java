package br.com.condominio.financeiro.fechamento;

import java.math.BigDecimal;
import java.util.List;

/** Serializa os saldos por conta do fechamento em JSON preservando precisão decimal (FIN-056). */
public final class SerializadorSaldosFechamento {

  private SerializadorSaldosFechamento() {}

  public static String serializar(List<SaldoContaFechamento> saldos) {
    StringBuilder sb = new StringBuilder();
    sb.append('[');
    for (int i = 0; i < saldos.size(); i++) {
      if (i > 0) {
        sb.append(',');
      }
      SaldoContaFechamento s = saldos.get(i);
      sb.append("{\"contaId\":").append(s.contaId());
      sb.append(",\"contaNome\":\"").append(escapar(s.contaNome())).append('"');
      sb.append(",\"saldoCalculado\":").append(numeroOuNull(s.saldoCalculado()));
      sb.append(",\"saldoExtrato\":").append(numeroOuNull(s.saldoExtrato()));
      sb.append(",\"diferenca\":").append(numeroOuNull(s.diferenca()));
      sb.append('}');
    }
    sb.append(']');
    return sb.toString();
  }

  private static String numeroOuNull(BigDecimal valor) {
    return valor == null ? "null" : valor.toPlainString();
  }

  private static String escapar(String texto) {
    if (texto == null) {
      return "";
    }
    return texto
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\n", "\\n")
        .replace("\r", "\\r");
  }
}
