package br.com.condominio.financeiro.despesa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.carga.ImportadorCarga;
import br.com.condominio.financeiro.comum.lista.ConsultaLista;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixo;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixoConfig;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lista de despesas sobre os 553 dados migrados (FIN-031, FIN-100): paginação no banco, ordenação
 * por coluna, filtros, busca sem acento, ordem inválida e resposta parcial HTMX.
 */
@AutoConfigureMockMvc
@Import(UsuarioAtualFixoConfig.class)
@Transactional
class ListaDespesasWebTest extends IntegracaoTest {

  @Autowired MockMvc mvc;
  @Autowired DespesaService servico;
  @Autowired List<ImportadorCarga> importadores;
  @Autowired UsuarioAtualFixo usuarioAtual;
  @Autowired JdbcTemplate jdbc;

  @BeforeEach
  void carregarDadosMigrados() throws Exception {
    assumeTrue(
        Files.exists(Path.of("dados", "despesas_migradas.csv")),
        "dados/despesas_migradas.csv não está no disco.");

    jdbc.execute("DELETE FROM alerta");
    jdbc.execute("DELETE FROM comprovante");
    jdbc.execute("DELETE FROM despesa");
    jdbc.execute("DELETE FROM transferencia_interna");
    jdbc.execute("DELETE FROM contrato");
    jdbc.execute("DELETE FROM orcamento");
    jdbc.execute("DELETE FROM fornecedor");
    jdbc.execute("DELETE FROM categoria");
    jdbc.execute("DELETE FROM alcada");
    jdbc.execute("DELETE FROM conta");

    for (ImportadorCarga imp : importadores) {
      imp.importar();
    }
    usuarioAtual.definir(Usuario.novo("fin-lista@condominio.com", "Financeiro", Perfil.FINANCEIRO));
  }

  private String html(org.springframework.test.web.servlet.RequestBuilder req) throws Exception {
    return mvc.perform(req)
        .andExpect(status().isOk())
        .andReturn()
        .getResponse()
        .getContentAsString();
  }

  @Test
  void primeiraPaginaMostraContagemEPaginacao() throws Exception {
    // As 18 transferências migradas não aparecem como despesa: 535 de 553.
    String pagina = html(get("/despesas"));
    assertThat(pagina)
        .contains("Mostrando <span class=\"font-semibold\">1–25</span>")
        .contains("535")
        .contains("aria-label=\"Paginação\"")
        .contains("Próxima")
        .contains("aria-sort=\"descending\"");
  }

  @Test
  void segundaPaginaETamanho50() throws Exception {
    assertThat(html(get("/despesas").param("pagina", "2"))).contains("26–50").contains("535");
    assertThat(html(get("/despesas").param("pagina", "2").param("tamanho", "50")))
        .contains("51–100");
    // Página além do fim cai na última; tamanho fora da lista volta para 25.
    assertThat(html(get("/despesas").param("pagina", "999").param("tamanho", "7")))
        .contains("526–535");
  }

  @Test
  void ordenaPorValorPeloBancoNasDuasDirecoes() {
    FiltroDespesas semFiltro = new FiltroDespesas(null, null, null, null, null, false, null);
    Page<ItemListaDespesa> maiores =
        servico.listar(
            semFiltro, ConsultaLista.de(null, "1", "25", "-valor", FiltroDespesas.ORDENACAO));
    Page<ItemListaDespesa> menores =
        servico.listar(
            semFiltro, ConsultaLista.de(null, "1", "25", "valor", FiltroDespesas.ORDENACAO));
    for (int i = 1; i < maiores.getContent().size(); i++) {
      assertThat(maiores.getContent().get(i - 1).despesa().getValorTotal())
          .isGreaterThanOrEqualTo(maiores.getContent().get(i).despesa().getValorTotal());
      assertThat(menores.getContent().get(i - 1).despesa().getValorTotal())
          .isLessThanOrEqualTo(menores.getContent().get(i).despesa().getValorTotal());
    }
    assertThat(maiores.getContent().get(0).despesa().getValorTotal())
        .isGreaterThan(menores.getContent().get(0).despesa().getValorTotal());
  }

  @Test
  void cabecalhoOrdenadoMarcaColunaELinkInverteDirecao() throws Exception {
    String pagina = html(get("/despesas").param("ordem", "-valor"));
    assertThat(pagina)
        .contains("href=\"/despesas?ordem=valor\"")
        .containsPattern("aria-sort=\"descending\">\\s*<a href=\"/despesas\\?ordem=valor\"");
  }

  @Test
  void ordemInvalidaCaiNoPadraoSemErro() throws Exception {
    String pagina =
        html(
            get("/despesas").param("ordem", "valorTotal; drop table despesa").param("pagina", "x"));
    assertThat(pagina).contains("1–25").contains("535");
    ConsultaLista c = ConsultaLista.de(null, null, null, "-id", FiltroDespesas.ORDENACAO);
    assertThat(c.chaveOrdem()).isEqualTo("competencia");
  }

  @Test
  void filtrosComAlertaEOrigemFundoDeReservaSobreDadosMigrados() throws Exception {
    // Aceite FIN-031: filtro "com alerta" + "origem fundo de reserva" sobre os dados migrados.
    FiltroDespesas filtroAceite =
        new FiltroDespesas(null, null, null, null, OrigemRecurso.FUNDO_RESERVA, true, null);
    Page<ItemListaDespesa> filtradas =
        servico.listar(
            filtroAceite, ConsultaLista.de(null, null, "50", "-valor", FiltroDespesas.ORDENACAO));
    assertThat(filtradas.getContent()).isNotEmpty();
    assertThat(filtradas.getContent())
        .allSatisfy(item -> {
          assertThat(item.despesa().getOrigemRecurso()).isEqualTo(OrigemRecurso.FUNDO_RESERVA);
          assertThat(item.temAlerta()).isTrue();
        });

    // Filtro por mês e status.
    FiltroDespesas porMes =
        new FiltroDespesas("2026-01", null, null, StatusDespesa.MIGRADA, null, false, null);
    Page<ItemListaDespesa> jan2026 =
        servico.listar(porMes, ConsultaLista.padrao(FiltroDespesas.ORDENACAO));
    assertThat(jan2026.getContent()).isNotEmpty();
    assertThat(jan2026.getContent())
        .allMatch(i ->
            i.despesa().getCompetencia().getYear() == 2026
                && i.despesa().getCompetencia().getMonthValue() == 1);

    // Na tela: filtro ativo aparece com link para tirar; status inválido é ignorado.
    String pagina =
        html(get("/despesas").param("origem", "FUNDO_RESERVA").param("comAlerta", "true"));
    assertThat(pagina)
        .contains("Origem: Fundo de reserva")
        .contains("Com alerta")
        .contains("Limpar filtros");
    assertThat(html(get("/despesas").param("status", "NAO_EXISTE"))).contains("535");
  }

  @Test
  void buscaSemDiferencaDeAcentoNemMaiuscula() throws Exception {
    FiltroDespesas busca = new FiltroDespesas(null, null, null, null, null, false, "SUPER MARIO");
    Page<ItemListaDespesa> achadas =
        servico.listar(
            busca, ConsultaLista.de("SUPER MARIO", null, null, null, FiltroDespesas.ORDENACAO));
    assertThat(achadas.getContent()).isNotEmpty();
    assertThat(achadas.getContent())
        .allSatisfy(i -> assertThat(i.despesa().getFornecedor().getNome()).contains("Mário"));

    String pagina = html(get("/despesas").param("q", "super mario"));
    assertThat(pagina).contains("Super Mário").contains("Busca: super mario");
    assertThat(html(get("/despesas").param("q", "zzz-nada-assim")))
        .contains("Nenhum resultado com esses filtros.");
  }

  @Test
  void htmxDevolveSoOsResultadosEVaria() throws Exception {
    var resposta =
        mvc.perform(
                get("/despesas")
                    .header("HX-Request", "true")
                    .param("comAlerta", "true")
                    .param("origem", "FUNDO_RESERVA")
                    .param("ordem", "valor"))
            .andExpect(status().isOk())
            .andExpect(header().stringValues("Vary", org.hamcrest.Matchers.hasItem("HX-Request")))
            .andReturn();
    String fragmento = resposta.getResponse().getContentAsString();
    assertThat(fragmento)
        .contains("id=\"resultados-despesas\"")
        .doesNotContain("<!doctype html>")
        .contains("name=\"ordem\"");

    // Restauração de histórico pede a página inteira.
    String inteira =
        html(
            get("/despesas")
                .header("HX-Request", "true")
                .header("HX-History-Restore-Request", "true"));
    assertThat(inteira).containsIgnoringCase("<!doctype html>");
  }
}
