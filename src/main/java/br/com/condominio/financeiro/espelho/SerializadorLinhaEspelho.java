package br.com.condominio.financeiro.espelho;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Serializa e desserializa a linha da planilha em JSON preservando números como {@link BigDecimal}
 * (sem perda de precisão por ponto flutuante) e textos com escape RFC 8259 (FIN-083).
 */
public final class SerializadorLinhaEspelho {

  private SerializadorLinhaEspelho() {}

  public static String serializar(List<?> valores) {
    StringBuilder sb = new StringBuilder();
    sb.append('[');
    for (int i = 0; i < valores.size(); i++) {
      if (i > 0) {
        sb.append(',');
      }
      Object v = valores.get(i);
      if (v == null) {
        sb.append("\"\"");
      } else if (v instanceof BigDecimal bd) {
        sb.append(bd.toPlainString());
      } else if (v instanceof Number n) {
        sb.append(n);
      } else {
        escreverString(sb, v.toString());
      }
    }
    sb.append(']');
    return sb.toString();
  }

  public static List<Object> desserializar(String json) {
    if (json == null) {
      throw new ErroEspelhoException("JSON da linha do espelho está vazio.");
    }
    Leitor leitor = new Leitor(json);
    return leitor.lerArray();
  }

  private static void escreverString(StringBuilder sb, String texto) {
    sb.append('"');
    for (int i = 0; i < texto.length(); i++) {
      char c = texto.charAt(i);
      switch (c) {
        case '"' -> sb.append("\\\"");
        case '\\' -> sb.append("\\\\");
        case '\n' -> sb.append("\\n");
        case '\r' -> sb.append("\\r");
        case '\t' -> sb.append("\\t");
        default -> {
          if (c < 0x20) {
            sb.append(String.format("\\u%04x", (int) c));
          } else {
            sb.append(c);
          }
        }
      }
    }
    sb.append('"');
  }

  private static final class Leitor {
    private final String s;
    private int pos;

    Leitor(String s) {
      this.s = s;
    }

    List<Object> lerArray() {
      pularEspacos();
      exigir('[');
      List<Object> lista = new ArrayList<>();
      pularEspacos();
      if (pos < s.length() && s.charAt(pos) == ']') {
        pos++;
        return lista;
      }
      while (true) {
        pularEspacos();
        lista.add(lerValor());
        pularEspacos();
        if (pos < s.length() && s.charAt(pos) == ',') {
          pos++;
        } else {
          break;
        }
      }
      exigir(']');
      return lista;
    }

    private Object lerValor() {
      if (pos >= s.length()) {
        throw new ErroEspelhoException("JSON da linha do espelho truncado.");
      }
      char c = s.charAt(pos);
      if (c == '"') {
        return lerString();
      }
      if (c == 'n' && s.startsWith("null", pos)) {
        pos += 4;
        return "";
      }
      if (c == '-' || (c >= '0' && c <= '9')) {
        return lerNumero();
      }
      throw new ErroEspelhoException(
          "Token inesperado no JSON da linha do espelho na posição " + pos + ": " + c);
    }

    private String lerString() {
      exigir('"');
      StringBuilder sb = new StringBuilder();
      while (pos < s.length()) {
        char c = s.charAt(pos++);
        if (c == '"') {
          return sb.toString();
        }
        if (c == '\\') {
          if (pos >= s.length()) {
            throw new ErroEspelhoException("Escape incompleto no JSON da linha do espelho.");
          }
          char esc = s.charAt(pos++);
          switch (esc) {
            case '"', '\\', '/' -> sb.append(esc);
            case 'n' -> sb.append('\n');
            case 'r' -> sb.append('\r');
            case 't' -> sb.append('\t');
            case 'b' -> sb.append('\b');
            case 'f' -> sb.append('\f');
            case 'u' -> {
              String hex = s.substring(pos, pos + 4);
              pos += 4;
              sb.append((char) Integer.parseInt(hex, 16));
            }
            default -> throw new ErroEspelhoException("Escape inválido no JSON: \\" + esc);
          }
        } else {
          sb.append(c);
        }
      }
      throw new ErroEspelhoException("String não fechada no JSON da linha do espelho.");
    }

    private BigDecimal lerNumero() {
      int inicio = pos;
      while (pos < s.length()) {
        char c = s.charAt(pos);
        if ((c >= '0' && c <= '9') || c == '-' || c == '+' || c == '.' || c == 'e' || c == 'E') {
          pos++;
        } else {
          break;
        }
      }
      return new BigDecimal(s.substring(inicio, pos));
    }

    private void pularEspacos() {
      while (pos < s.length() && Character.isWhitespace(s.charAt(pos))) {
        pos++;
      }
    }

    private void exigir(char esperado) {
      if (pos >= s.length() || s.charAt(pos) != esperado) {
        throw new ErroEspelhoException(
            "Esperado '" + esperado + "' no JSON da linha do espelho na posição " + pos + ".");
      }
      pos++;
    }
  }
}
