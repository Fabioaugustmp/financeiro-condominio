package br.com.condominio.financeiro.comum.lista;

import jakarta.servlet.http.HttpServletRequest;

/** Decide quando responder só o fragmento da lista a uma requisição HTMX (FIN-100). */
public final class Htmx {

  private Htmx() {}

  /**
   * Verdadeiro para requisições HTMX comuns. Restauração de histórico (voltar no navegador sem
   * cópia em cache) e navegação com {@code hx-boost} pedem a página inteira.
   */
  public static boolean parcial(HttpServletRequest requisicao) {
    return requisicao.getHeader("HX-Request") != null
        && requisicao.getHeader("HX-History-Restore-Request") == null
        && requisicao.getHeader("HX-Boosted") == null;
  }
}
