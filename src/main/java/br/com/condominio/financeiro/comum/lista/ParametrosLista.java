package br.com.condominio.financeiro.comum.lista;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.Locale;

/**
 * Leitura tolerante dos filtros de uma lista (FIN-100). Os filtros chegam como texto da URL; valor
 * inválido (link editado à mão, opção que deixou de existir) vira "sem filtro" em vez de erro 400.
 */
public final class ParametrosLista {

  private ParametrosLista() {}

  public static Long longo(String texto) {
    if (texto == null || texto.isBlank()) {
      return null;
    }
    try {
      return Long.valueOf(texto.strip());
    } catch (NumberFormatException e) {
      return null;
    }
  }

  public static <E extends Enum<E>> E enumeracao(Class<E> tipo, String texto) {
    if (texto == null || texto.isBlank()) {
      return null;
    }
    try {
      return Enum.valueOf(tipo, texto.strip().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException e) {
      return null;
    }
  }

  /** "true", "on" e "1" ligam o filtro; qualquer outro valor desliga. */
  public static boolean ligado(String texto) {
    if (texto == null) {
      return false;
    }
    String t = texto.strip().toLowerCase(Locale.ROOT);
    return t.equals("true") || t.equals("on") || t.equals("1");
  }

  /** Competência ({@code 2026-10}) no dia 1, ou {@code null} se vazia ou inválida. */
  public static LocalDate competencia(String texto) {
    if (texto == null || texto.isBlank()) {
      return null;
    }
    try {
      return YearMonth.parse(texto.strip()).atDay(1);
    } catch (DateTimeParseException e) {
      return null;
    }
  }
}
