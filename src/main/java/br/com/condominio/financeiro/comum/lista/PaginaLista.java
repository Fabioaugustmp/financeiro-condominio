package br.com.condominio.financeiro.comum.lista;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * O que os fragmentos de {@code templates/fragmentos/lista.html} precisam para desenhar uma lista
 * (FIN-100): itens da página, contagem, links de paginação, de ordenação e de tamanho, e os filtros
 * ativos com o link para tirar cada um. Os links preservam todo o estado da tela na URL.
 *
 * <p>Só monta texto e links; nenhuma regra de negócio fica aqui.
 */
public final class PaginaLista<T> {

  /** Filtro aplicado, mostrado como "Rótulo: valor" com link para removê-lo. */
  public record FiltroAtivo(String rotulo, String valor, String urlRemover) {}

  /** Item da barra de paginação: número da página ou reticências (numero = 0). */
  public record ItemPaginacao(int numero, boolean atual) {
    public boolean reticencias() {
      return numero == 0;
    }
  }

  private record Filtro(String parametro, String valor, String rotulo, String valorExibido) {}

  private final Page<T> pagina;
  private final ConsultaLista consulta;
  private final String caminho;
  private final String alvo;
  private final List<Filtro> filtros = new ArrayList<>();

  private PaginaLista(Page<T> pagina, ConsultaLista consulta, String caminho, String alvo) {
    this.pagina = pagina;
    this.consulta = consulta;
    this.caminho = caminho;
    this.alvo = alvo;
  }

  /**
   * @param caminho rota da tela, por exemplo {@code /despesas}
   * @param alvo id do elemento que o HTMX troca, por exemplo {@code resultados-despesas}
   */
  public static <T> PaginaLista<T> de(
      Page<T> pagina, ConsultaLista consulta, String caminho, String alvo) {
    return new PaginaLista<>(pagina, consulta, caminho, alvo);
  }

  /** Filtro da tela. Valor vazio é ignorado. Com rótulo, aparece como filtro ativo removível. */
  public PaginaLista<T> filtro(String parametro, Object valor, String rotulo, String exibido) {
    if (valor != null && !valor.toString().isBlank()) {
      filtros.add(new Filtro(parametro, valor.toString().strip(), rotulo, exibido));
    }
    return this;
  }

  /** Filtro booleano: só entra na URL quando ligado. */
  public PaginaLista<T> filtro(String parametro, boolean ligado, String rotulo) {
    if (ligado) {
      filtros.add(new Filtro(parametro, "true", rotulo, null));
    }
    return this;
  }

  // ---- Dados ------------------------------------------------------------------------------

  public List<T> getItens() {
    return pagina.getContent();
  }

  public Page<T> getPagina() {
    return pagina;
  }

  public ConsultaLista getConsulta() {
    return consulta;
  }

  public String getCaminho() {
    return caminho;
  }

  public String getAlvo() {
    return alvo;
  }

  public long getTotal() {
    return pagina.getTotalElements();
  }

  public boolean isVazia() {
    return pagina.getContent().isEmpty();
  }

  /** Número da página atual, a partir de 1. */
  public int getNumero() {
    return pagina.getNumber() + 1;
  }

  public int getTotalPaginas() {
    return Math.max(1, pagina.getTotalPages());
  }

  /** Posição do primeiro item mostrado ("Mostrando 26–50 de 312"). */
  public long getInicio() {
    return isVazia() ? 0 : pagina.getPageable().getOffset() + 1;
  }

  public long getFim() {
    return isVazia() ? 0 : pagina.getPageable().getOffset() + pagina.getNumberOfElements();
  }

  public boolean isTemAnterior() {
    return pagina.hasPrevious();
  }

  public boolean isTemProxima() {
    return pagina.hasNext();
  }

  /** Há busca ou filtro aplicado (muda o texto da tela vazia e mostra "Limpar filtros"). */
  public boolean isFiltrada() {
    return consulta.temBusca() || !filtros.isEmpty();
  }

  public List<FiltroAtivo> getFiltrosAtivos() {
    List<FiltroAtivo> ativos = new ArrayList<>();
    if (consulta.temBusca()) {
      ativos.add(new FiltroAtivo("Busca", consulta.busca(), url(1, null, true, null)));
    }
    for (Filtro f : filtros) {
      if (f.rotulo() != null) {
        ativos.add(new FiltroAtivo(f.rotulo(), f.valorExibido(), url(1, null, false, f)));
      }
    }
    return ativos;
  }

  public List<Integer> getTamanhos() {
    return ConsultaLista.TAMANHOS;
  }

  public List<Ordenacao.Coluna> getColunas() {
    return consulta.ordenacao().getColunas();
  }

  /**
   * Páginas a mostrar: primeira, última, a atual e duas vizinhas; buracos viram reticências.
   * Exemplo na página 6 de 13: 1 … 4 5 6 7 8 … 13.
   */
  public List<ItemPaginacao> getPaginas() {
    int atual = getNumero();
    int total = getTotalPaginas();
    List<ItemPaginacao> itens = new ArrayList<>();
    int anterior = 0;
    for (int n = 1; n <= total; n++) {
      boolean mostrar = n == 1 || n == total || Math.abs(n - atual) <= 2;
      if (!mostrar) {
        continue;
      }
      if (anterior != 0 && n - anterior > 1) {
        itens.add(new ItemPaginacao(0, false));
      }
      itens.add(new ItemPaginacao(n, n == atual));
      anterior = n;
    }
    return itens;
  }

  // ---- Ordenação --------------------------------------------------------------------------

  public boolean ordenadaPor(String chave) {
    return consulta.chaveOrdem().equals(chave);
  }

  /** Valor de {@code aria-sort} do cabeçalho. */
  public String ariaSort(String chave) {
    if (!ordenadaPor(chave)) {
      return "none";
    }
    return consulta.decrescente() ? "descending" : "ascending";
  }

  public String rotulo(String chave) {
    Ordenacao.Coluna c = consulta.ordenacao().coluna(chave);
    return c == null ? chave : c.rotulo();
  }

  /** Clicar na coluna já ordenada inverte a direção; noutra coluna, usa a direção natural dela. */
  public String urlOrdem(String chave) {
    Ordenacao.Coluna c = consulta.ordenacao().coluna(chave);
    boolean desc = ordenadaPor(chave) ? !consulta.decrescente() : c != null && c.desc();
    return url(1, (desc ? "-" : "") + chave, false, null);
  }

  // ---- Links ------------------------------------------------------------------------------

  public String urlPagina(int numero) {
    return url(numero, null, false, null);
  }

  public String urlTamanho(int tamanho) {
    return montar(1, consulta.ordem(), tamanho, false, null);
  }

  /** Outra rota com a mesma busca, filtros e ordem, sem paginação (por exemplo, exportar CSV). */
  public String urlPara(String outroCaminho) {
    UriComponentsBuilder b = UriComponentsBuilder.fromPath(outroCaminho);
    if (consulta.temBusca()) {
      b.queryParam("q", consulta.busca());
    }
    for (Filtro f : filtros) {
      b.queryParam(f.parametro(), f.valor());
    }
    if (!consulta.ordemPadrao()) {
      b.queryParam("ordem", consulta.ordem());
    }
    return b.build().encode().toUriString();
  }

  /** Tira a busca e todos os filtros, mantendo ordem e tamanho. */
  public String getUrlLimpar() {
    UriComponentsBuilder b = UriComponentsBuilder.fromPath(caminho);
    acrescentarOrdemETamanho(b, consulta.ordem(), consulta.tamanho());
    return b.build().encode().toUriString();
  }

  /** Parâmetros de estado que não estão nos campos do formulário de filtros. */
  public Map<String, String> getEstado() {
    Map<String, String> estado = new LinkedHashMap<>();
    if (!consulta.ordemPadrao()) {
      estado.put("ordem", consulta.ordem());
    }
    if (consulta.tamanho() != ConsultaLista.TAMANHO_PADRAO) {
      estado.put("tamanho", String.valueOf(consulta.tamanho()));
    }
    return estado;
  }

  private String url(int numero, String ordem, boolean semBusca, Filtro semFiltro) {
    return montar(
        numero, ordem == null ? consulta.ordem() : ordem, consulta.tamanho(), semBusca, semFiltro);
  }

  private String montar(int numero, String ordem, int tamanho, boolean semBusca, Filtro semFiltro) {
    UriComponentsBuilder b = UriComponentsBuilder.fromPath(caminho);
    if (!semBusca && consulta.temBusca()) {
      b.queryParam("q", consulta.busca());
    }
    for (Filtro f : filtros) {
      if (f != semFiltro) {
        b.queryParam(f.parametro(), f.valor());
      }
    }
    acrescentarOrdemETamanho(b, ordem, tamanho);
    if (numero > 1) {
      b.queryParam("pagina", numero);
    }
    return b.build().encode().toUriString();
  }

  private void acrescentarOrdemETamanho(UriComponentsBuilder b, String ordem, int tamanho) {
    String padrao =
        (consulta.ordenacao().padraoDecrescente() ? "-" : "") + consulta.ordenacao().chavePadrao();
    if (!ordem.equals(padrao)) {
      b.queryParam("ordem", ordem);
    }
    if (tamanho != ConsultaLista.TAMANHO_PADRAO) {
      b.queryParam("tamanho", tamanho);
    }
  }
}
