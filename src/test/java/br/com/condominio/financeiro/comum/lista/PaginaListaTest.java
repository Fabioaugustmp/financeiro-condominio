package br.com.condominio.financeiro.comum.lista;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/** Regras do padrão de lista sem banco: parâmetros tolerantes, lista branca, URLs e páginas. */
class PaginaListaTest {

  private static final Ordenacao ORDENACAO =
      Ordenacao.decrescentePor("data")
          .colunaDecrescente("data", "Data", "data")
          .coluna("nome", "Nome", "fornecedor.nome")
          .desempate("id");

  private static Page<Integer> pagina(ConsultaLista consulta, long total) {
    Pageable p = consulta.pageable();
    int inicio = (int) p.getOffset();
    int fim = (int) Math.min(total, inicio + p.getPageSize());
    List<Integer> itens = IntStream.range(inicio, Math.max(inicio, fim)).boxed().toList();
    return new PageImpl<>(itens, p, total);
  }

  @Test
  void parametrosInvalidosCaemNoPadraoSemErro() {
    ConsultaLista c = ConsultaLista.de("  ", "-3", "7", "senha;drop", ORDENACAO);
    assertThat(c.pagina()).isEqualTo(1);
    assertThat(c.tamanho()).isEqualTo(25);
    assertThat(c.chaveOrdem()).isEqualTo("data");
    assertThat(c.decrescente()).isTrue();
    assertThat(c.ordemPadrao()).isTrue();
    assertThat(c.temBusca()).isFalse();
    assertThat(c.sort()).isEqualTo(Sort.by(Sort.Order.desc("data"), Sort.Order.desc("id")));

    ConsultaLista nome = ConsultaLista.de("x", "abc", "50", "nome", ORDENACAO);
    assertThat(nome.ordem()).isEqualTo("nome");
    assertThat(nome.tamanho()).isEqualTo(50);
    assertThat(nome.sort())
        .isEqualTo(Sort.by(Sort.Order.asc("fornecedor.nome"), Sort.Order.asc("id")));
    assertThat(ConsultaLista.de(null, null, null, "-nome", ORDENACAO).ordem()).isEqualTo("-nome");
    assertThat(ConsultaLista.de("a".repeat(500), null, null, null, ORDENACAO).busca()).hasSize(100);
  }

  @Test
  void paginaAlemDoFimVaiParaAUltima() {
    ConsultaLista c = ConsultaLista.de(null, "999", null, null, ORDENACAO);
    Page<Integer> resultado = c.executar(p -> pagina(c.naPagina(p.getPageNumber() + 1), 60));
    assertThat(resultado.getNumber()).isEqualTo(2);
    assertThat(resultado.getContent()).hasSize(10);
  }

  @Test
  void paginasComReticenciasEContagem() {
    ConsultaLista c = ConsultaLista.de("café", "6", null, "nome", ORDENACAO);
    PaginaLista<Integer> lista =
        PaginaLista.de(pagina(c, 312), c, "/despesas", "resultados-despesas")
            .filtro("status", "APROVADA", "Status", "Aprovada")
            .filtro("comAlerta", true, "Com alerta")
            .filtro("categoriaId", null, "Categoria", "—");

    assertThat(lista.getInicio()).isEqualTo(126);
    assertThat(lista.getFim()).isEqualTo(150);
    assertThat(lista.getTotalPaginas()).isEqualTo(13);
    assertThat(lista.getPaginas())
        .extracting(PaginaLista.ItemPaginacao::numero)
        .containsExactly(1, 0, 4, 5, 6, 7, 8, 0, 13);
    assertThat(lista.getPaginas().get(1).reticencias()).isTrue();
    assertThat(lista.isTemAnterior()).isTrue();
    assertThat(lista.isTemProxima()).isTrue();

    assertThat(lista.getFiltrosAtivos())
        .extracting(PaginaLista.FiltroAtivo::rotulo)
        .containsExactly("Busca", "Status", "Com alerta");
    assertThat(lista.getFiltrosAtivos().get(1).urlRemover())
        .isEqualTo("/despesas?q=caf%C3%A9&comAlerta=true&ordem=nome");

    assertThat(lista.urlPagina(7))
        .isEqualTo("/despesas?q=caf%C3%A9&status=APROVADA&comAlerta=true&ordem=nome&pagina=7");
    assertThat(lista.getUrlLimpar()).isEqualTo("/despesas?ordem=nome");
    assertThat(lista.urlPara("/despesas/exportar.csv"))
        .isEqualTo("/despesas/exportar.csv?q=caf%C3%A9&status=APROVADA&comAlerta=true&ordem=nome");
    assertThat(lista.getEstado()).containsEntry("ordem", "nome").doesNotContainKey("tamanho");
  }

  @Test
  void cliqueNaColunaOrdenadaInverteEAOutraUsaDirecaoNatural() {
    ConsultaLista c = ConsultaLista.padrao(ORDENACAO);
    PaginaLista<Integer> lista = PaginaLista.de(pagina(c, 3), c, "/x", "alvo");
    assertThat(lista.ariaSort("data")).isEqualTo("descending");
    assertThat(lista.ariaSort("nome")).isEqualTo("none");
    assertThat(lista.urlOrdem("data")).isEqualTo("/x?ordem=data");
    assertThat(lista.urlOrdem("nome")).isEqualTo("/x?ordem=nome");
    assertThat(lista.rotulo("nome")).isEqualTo("Nome");
    assertThat(lista.getTotalPaginas()).isEqualTo(1);
    assertThat(lista.getPaginas()).hasSize(1);
    assertThat(lista.isFiltrada()).isFalse();
  }

  @Test
  void buscaIgnoraAcentoEMaiusculaEEscapaCuringas() {
    assertThat(BuscaTexto.normalizar("  Super MÁRIO Ção ")).isEqualTo("super mario cao");
    assertThat(BuscaTexto.normalizar("50%_a\\b")).isEqualTo("50\\%\\_a\\\\b");
    assertThat(BuscaTexto.normalizar(null)).isEmpty();
  }

  @Test
  void parametrosToleramLixo() {
    assertThat(ParametrosLista.longo("12")).isEqualTo(12L);
    assertThat(ParametrosLista.longo("x")).isNull();
    assertThat(ParametrosLista.enumeracao(Sort.Direction.class, "ASC"))
        .isEqualTo(Sort.Direction.ASC);
    assertThat(ParametrosLista.enumeracao(Sort.Direction.class, "NAO")).isNull();
    assertThat(ParametrosLista.ligado("true")).isTrue();
    assertThat(ParametrosLista.ligado(null)).isFalse();
    assertThat(ParametrosLista.competencia("2026-10")).hasToString("2026-10-01");
    assertThat(ParametrosLista.competencia("10/2026x")).isNull();
  }
}
