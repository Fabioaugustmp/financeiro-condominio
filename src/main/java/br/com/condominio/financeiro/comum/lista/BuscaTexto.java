package br.com.condominio.financeiro.comum.lista;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Busca por texto sem diferença de acento nem de maiúscula (FIN-100), sem extensão do PostgreSQL: a
 * coluna passa por {@code lower(translate(coluna, 'ÁÀ…', 'AA…'))} e o termo é normalizado da mesma
 * forma em Java. Cobre as letras acentuadas do português; outras ficam como estão.
 */
public final class BuscaTexto {

  static final String COM_ACENTO = "ÁÀÂÃÄÉÈÊËÍÌÎÏÓÒÔÕÖÚÙÛÜÇÑáàâãäéèêëíìîïóòôõöúùûüçñ";
  static final String SEM_ACENTO = "AAAAAEEEEIIIIOOOOOUUUUCNaaaaaeeeeiiiiooooouuuucn";
  private static final char ESCAPE = '\\';

  private BuscaTexto() {}

  /** Termo sem acento, em minúsculas, com {@code %}, {@code _} e {@code \} escapados. */
  public static String normalizar(String termo) {
    if (termo == null) {
      return "";
    }
    String semAcento =
        Normalizer.normalize(termo.strip(), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    String minusculo = semAcento.toLowerCase(Locale.ROOT);
    StringBuilder sb = new StringBuilder(minusculo.length());
    for (char c : minusculo.toCharArray()) {
      if (c == '%' || c == '_' || c == ESCAPE) {
        sb.append(ESCAPE);
      }
      sb.append(c);
    }
    return sb.toString();
  }

  /** Expressão da coluna sem acento e em minúsculas, para comparar com {@link #normalizar}. */
  public static Expression<String> semAcento(CriteriaBuilder cb, Expression<String> campo) {
    return cb.lower(
        cb.function(
            "translate", String.class, campo, cb.literal(COM_ACENTO), cb.literal(SEM_ACENTO)));
  }

  /** Predicado "algum dos campos contém o termo". Termo vazio devolve {@code null} (sem filtro). */
  @SafeVarargs
  public static Predicate contem(CriteriaBuilder cb, String termo, Expression<String>... campos) {
    String normalizado = normalizar(termo);
    if (normalizado.isEmpty()) {
      return null;
    }
    String padrao = "%" + normalizado + "%";
    List<Predicate> alternativas = new ArrayList<>();
    for (Expression<String> campo : campos) {
      alternativas.add(cb.like(semAcento(cb, campo), padrao, ESCAPE));
    }
    return cb.or(alternativas.toArray(new Predicate[0]));
  }
}
