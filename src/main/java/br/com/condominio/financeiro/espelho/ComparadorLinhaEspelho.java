package br.com.condominio.financeiro.espelho;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Compara a linha enviada à planilha com a linha lida de volta (regra 6 de ESPELHO_PLANILHA.md;
 * FIN-083).
 *
 * <p>Considera os detalhes normais do Google Sheets com {@code USER_ENTERED} + leitura {@code
 * UNFORMATTED_VALUE}: o apóstrofo inicial de texto não aparece na leitura de volta, números podem
 * voltar sem zeros à direita (ex.: {@code 100} para {@code 100.00}) e células vazias à direita são
 * omitidas pela API.
 */
public final class ComparadorLinhaEspelho {

  private ComparadorLinhaEspelho() {}

  public static List<String> diferencas(List<Object> enviada, List<Object> lida) {
    List<String> difs = new ArrayList<>();
    int largura = Math.max(enviada.size(), lida.size());
    for (int i = 0; i < largura; i++) {
      Object exp = i < enviada.size() ? enviada.get(i) : "";
      Object atu = i < lida.size() ? lida.get(i) : "";
      if (!celulaEquivalente(exp, atu)) {
        char col = (char) ('A' + i);
        difs.add("Coluna " + col + ": enviado '" + exp + "', lido '" + atu + "'");
      }
    }
    return difs;
  }

  private static boolean celulaEquivalente(Object enviada, Object lida) {
    String textoEnviado = normalizarEnviado(enviada);
    String textoLido = lida == null ? "" : lida.toString().trim();
    if (textoEnviado.isEmpty() && textoLido.isEmpty()) {
      return true;
    }
    if (enviada instanceof Number) {
      BigDecimal numEnv = paraBigDecimal(enviada);
      BigDecimal numLido = tentarBigDecimal(lida);
      if (numEnv != null && numLido != null) {
        return numEnv.compareTo(numLido) == 0;
      }
    }
    return textoEnviado.equals(textoLido);
  }

  private static String normalizarEnviado(Object valor) {
    if (valor == null) {
      return "";
    }
    String texto = valor.toString().trim();
    if (texto.startsWith("'")) {
      return texto.substring(1);
    }
    return texto;
  }

  private static BigDecimal paraBigDecimal(Object valor) {
    if (valor instanceof BigDecimal bd) {
      return bd;
    }
    return tentarBigDecimal(valor);
  }

  private static BigDecimal tentarBigDecimal(Object valor) {
    if (valor == null) {
      return null;
    }
    if (valor instanceof BigDecimal bd) {
      return bd;
    }
    if (valor instanceof Number n) {
      return new BigDecimal(n.toString());
    }
    try {
      return new BigDecimal(valor.toString().trim());
    } catch (NumberFormatException e) {
      return null;
    }
  }
}
