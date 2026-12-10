package br.com.condominio.financeiro.comum.lista;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Sort;

/**
 * Lista branca de colunas ordenáveis de uma tela (FIN-100). O parâmetro {@code ordem} da URL só é
 * aceito se a chave estiver aqui; qualquer outro valor cai na ordenação padrão. O nome que vai ao
 * banco é sempre o da propriedade declarada, nunca o texto recebido.
 *
 * <p>Formato do parâmetro: {@code ordem=valor} (crescente) ou {@code ordem=-valor} (decrescente).
 */
public final class Ordenacao {

  /** Uma coluna ordenável: chave da URL, rótulo da tela e propriedades JPA, em ordem. */
  public record Coluna(String chave, String rotulo, List<String> propriedades, boolean desc) {}

  private final Map<String, Coluna> colunas = new LinkedHashMap<>();
  private final String chavePadrao;
  private final boolean padraoDecrescente;
  private final List<String> desempate = new ArrayList<>();

  private Ordenacao(String chavePadrao, boolean padraoDecrescente) {
    this.chavePadrao = chavePadrao;
    this.padraoDecrescente = padraoDecrescente;
  }

  /** Ordenação padrão crescente pela coluna indicada. */
  public static Ordenacao crescentePor(String chavePadrao) {
    return new Ordenacao(chavePadrao, false);
  }

  /** Ordenação padrão decrescente pela coluna indicada. */
  public static Ordenacao decrescentePor(String chavePadrao) {
    return new Ordenacao(chavePadrao, true);
  }

  /** Coluna cujo primeiro clique ordena de A a Z (texto). */
  public Ordenacao coluna(String chave, String rotulo, String... propriedades) {
    colunas.put(chave, new Coluna(chave, rotulo, List.of(propriedades), false));
    return this;
  }

  /** Coluna cujo primeiro clique ordena do maior para o menor (datas e valores). */
  public Ordenacao colunaDecrescente(String chave, String rotulo, String... propriedades) {
    colunas.put(chave, new Coluna(chave, rotulo, List.of(propriedades), true));
    return this;
  }

  /** Propriedades acrescentadas ao fim de toda ordenação para a paginação ser estável. */
  public Ordenacao desempate(String... propriedades) {
    desempate.addAll(List.of(propriedades));
    return this;
  }

  public boolean permite(String chave) {
    return chave != null && colunas.containsKey(chave);
  }

  public String chavePadrao() {
    return chavePadrao;
  }

  public boolean padraoDecrescente() {
    return padraoDecrescente;
  }

  public List<Coluna> getColunas() {
    return Collections.unmodifiableList(new ArrayList<>(colunas.values()));
  }

  public Coluna coluna(String chave) {
    return colunas.get(chave);
  }

  /** Sort do Spring Data para a chave (já validada) e a direção. */
  public Sort sort(String chave, boolean decrescente) {
    Coluna c = colunas.getOrDefault(chave, colunas.get(chavePadrao));
    List<Sort.Order> ordens = new ArrayList<>();
    for (String p : c.propriedades()) {
      ordens.add(decrescente ? Sort.Order.desc(p) : Sort.Order.asc(p));
    }
    for (String p : desempate) {
      ordens.add(decrescente ? Sort.Order.desc(p) : Sort.Order.asc(p));
    }
    return Sort.by(ordens);
  }
}
