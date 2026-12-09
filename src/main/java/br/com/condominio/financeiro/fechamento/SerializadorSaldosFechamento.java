package br.com.condominio.financeiro.fechamento;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Serializa e desserializa os saldos por conta do fechamento em JSON (FIN-056, FIN-067). */
public final class SerializadorSaldosFechamento {

  private static final Pattern OBJETO = Pattern.compile("\\{([^}]*)\\}");
  private static final Pattern CAMPO_ID = Pattern.compile("\"contaId\"\\s*:\\s*(\\d+)");
  private static final Pattern CAMPO_NOME =
      Pattern.compile("\"contaNome\"\\s*:\\s*\"((?:\\\\.|[^\"])*)\"");
  private static final Pattern CAMPO_CALCULADO =
      Pattern.compile("\"saldoCalculado\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?|null)");
  private static final Pattern CAMPO_EXTRATO =
      Pattern.compile("\"saldoExtrato\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?|null)");
  private static final Pattern CAMPO_DIFERENCA =
      Pattern.compile("\"diferenca\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?|null)");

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

  public static List<SaldoContaFechamento> desserializar(String json) {
    if (json == null || json.isBlank()) {
      return List.of();
    }
    List<SaldoContaFechamento> lista = new ArrayList<>();
    Matcher mObj = OBJETO.matcher(json);
    while (mObj.find()) {
      String corpo = mObj.group(1);
      Long contaId = extrairLong(CAMPO_ID, corpo);
      String contaNome = desescapar(extrairString(CAMPO_NOME, corpo));
      BigDecimal calculado = extrairDecimal(CAMPO_CALCULADO, corpo);
      BigDecimal extrato = extrairDecimal(CAMPO_EXTRATO, corpo);
      BigDecimal diferenca = extrairDecimal(CAMPO_DIFERENCA, corpo);
      if (contaNome != null) {
        lista.add(new SaldoContaFechamento(contaId, contaNome, calculado, extrato, diferenca));
      }
    }
    return lista;
  }

  private static Long extrairLong(Pattern padrao, String texto) {
    Matcher m = padrao.matcher(texto);
    return m.find() ? Long.valueOf(m.group(1)) : null;
  }

  private static String extrairString(Pattern padrao, String texto) {
    Matcher m = padrao.matcher(texto);
    return m.find() ? m.group(1) : null;
  }

  private static BigDecimal extrairDecimal(Pattern padrao, String texto) {
    Matcher m = padrao.matcher(texto);
    if (!m.find() || "null".equals(m.group(1))) {
      return null;
    }
    return new BigDecimal(m.group(1));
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

  private static String desescapar(String texto) {
    if (texto == null) {
      return null;
    }
    return texto
        .replace("\\\"", "\"")
        .replace("\\n", "\n")
        .replace("\\r", "\r")
        .replace("\\\\", "\\");
  }
}
