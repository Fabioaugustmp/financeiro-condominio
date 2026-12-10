package br.com.condominio.financeiro.comum;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Leitura e escrita de valores em reais digitados em formulário (FIN-095).
 *
 * <p>Regras de leitura: com vírgula, a vírgula é o separador decimal e os pontos são de milhar
 * ("1.234,56"). Sem vírgula, pontos em grupos de três dígitos são de milhar ("1.500" = 1500); um
 * ponto seguido de um ou dois dígitos é decimal ("150.00" = 150). "R$" e espaços são ignorados.
 */
public final class ValoresMonetarios {

  private static final Pattern SO_MILHAR = Pattern.compile("^-?\\d{1,3}(\\.\\d{3})+$");
  private static final Pattern NUMERO = Pattern.compile("^-?\\d+(\\.\\d+)?$");

  private ValoresMonetarios() {}

  /**
   * Converte o texto digitado em {@link BigDecimal} com escala 2. Devolve {@code null} se vazio.
   *
   * @throws IllegalArgumentException se o texto não for um valor em reais
   */
  public static BigDecimal ler(String texto) {
    if (texto == null) {
      return null;
    }
    String limpo = texto.replace("R$", "").replaceAll("[\\s\\u00a0]", "");
    if (limpo.isEmpty()) {
      return null;
    }
    String normalizado;
    if (limpo.contains(",")) {
      normalizado = limpo.replace(".", "").replace(',', '.');
    } else if (SO_MILHAR.matcher(limpo).matches()) {
      normalizado = limpo.replace(".", "");
    } else {
      normalizado = limpo;
    }
    if (!NUMERO.matcher(normalizado).matches()) {
      throw new IllegalArgumentException("Valor em reais inválido: " + texto);
    }
    return new BigDecimal(normalizado).setScale(2, RoundingMode.HALF_EVEN);
  }

  /** Escreve o valor no formato brasileiro, sem "R$": 1234.5 vira "1.234,50". */
  public static String escrever(BigDecimal valor) {
    if (valor == null) {
      return "";
    }
    DecimalFormat formato =
        new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.of("pt", "BR")));
    formato.setRoundingMode(RoundingMode.HALF_EVEN);
    return formato.format(valor);
  }
}
