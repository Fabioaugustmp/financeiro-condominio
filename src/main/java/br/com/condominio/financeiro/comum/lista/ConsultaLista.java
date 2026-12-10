package br.com.condominio.financeiro.comum.lista;

import java.util.List;
import java.util.function.Function;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * Parâmetros comuns de uma tela de lista, já validados (FIN-100): busca por texto, página (a partir
 * de 1, como aparece na URL), tamanho da página e ordenação permitida.
 *
 * <p>Valores inválidos nunca geram erro: página menor que 1 vira 1, tamanho fora de {@link
 * #TAMANHOS} vira {@link #TAMANHO_PADRAO} e ordem fora da lista branca vira a ordem padrão.
 */
public record ConsultaLista(
    String busca,
    int pagina,
    int tamanho,
    String chaveOrdem,
    boolean decrescente,
    Ordenacao ordenacao) {

  public static final int TAMANHO_PADRAO = 25;
  public static final List<Integer> TAMANHOS = List.of(25, 50, 100);
  private static final int TAMANHO_MAXIMO_BUSCA = 100;

  /** Lê os parâmetros crus da URL. Nunca lança exceção. */
  public static ConsultaLista de(
      String q, String pagina, String tamanho, String ordem, Ordenacao ordenacao) {
    String busca = q == null ? "" : q.strip();
    if (busca.length() > TAMANHO_MAXIMO_BUSCA) {
      busca = busca.substring(0, TAMANHO_MAXIMO_BUSCA);
    }
    int numero = Math.max(1, inteiro(pagina, 1));
    int tam = inteiro(tamanho, TAMANHO_PADRAO);
    if (!TAMANHOS.contains(tam)) {
      tam = TAMANHO_PADRAO;
    }
    String chave = ordenacao.chavePadrao();
    boolean desc = ordenacao.padraoDecrescente();
    if (ordem != null && !ordem.isBlank()) {
      String o = ordem.strip();
      boolean menos = o.startsWith("-");
      String candidata = menos ? o.substring(1) : o;
      if (ordenacao.permite(candidata)) {
        chave = candidata;
        desc = menos;
      }
    }
    return new ConsultaLista(busca, numero, tam, chave, desc, ordenacao);
  }

  /** Consulta padrão (primeira página, ordem padrão, sem busca). */
  public static ConsultaLista padrao(Ordenacao ordenacao) {
    return de(null, null, null, null, ordenacao);
  }

  private static int inteiro(String texto, int padrao) {
    if (texto == null || texto.isBlank()) {
      return padrao;
    }
    try {
      return Integer.parseInt(texto.strip());
    } catch (NumberFormatException e) {
      return padrao;
    }
  }

  public boolean temBusca() {
    return !busca.isEmpty();
  }

  public Sort sort() {
    return ordenacao.sort(chaveOrdem, decrescente);
  }

  /** Página do Spring Data (base zero). */
  public Pageable pageable() {
    return PageRequest.of(pagina - 1, tamanho, sort());
  }

  /**
   * Executa a consulta paginada no banco. Se a página pedida passou do fim (link antigo, filtro que
   * reduziu o total), devolve a última página existente em vez de uma lista vazia.
   */
  public <T> Page<T> executar(Function<Pageable, Page<T>> consulta) {
    Page<T> resultado = consulta.apply(pageable());
    if (resultado.getContent().isEmpty() && resultado.getTotalElements() > 0 && pagina > 1) {
      return consulta.apply(naPagina(resultado.getTotalPages()).pageable());
    }
    return resultado;
  }

  /** Mesma consulta em outra página (a partir de 1). */
  public ConsultaLista naPagina(int numero) {
    return new ConsultaLista(
        busca, Math.max(1, numero), tamanho, chaveOrdem, decrescente, ordenacao);
  }

  /** Valor do parâmetro {@code ordem} na URL: {@code valor} ou {@code -valor}. */
  public String ordem() {
    return (decrescente ? "-" : "") + chaveOrdem;
  }

  public boolean ordemPadrao() {
    return chaveOrdem.equals(ordenacao.chavePadrao())
        && decrescente == ordenacao.padraoDecrescente();
  }
}
