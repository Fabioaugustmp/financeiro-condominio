package br.com.condominio.financeiro.despesa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.carga.ImportadorCarga;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixo;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixoConfig;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Testes da FIN-031: listagem paginada, ordenação por data e valor, resposta parcial HTMX e filtro
 * combinado "com alerta" + "origem fundo de reserva" sobre os 553 dados migrados.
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

  @Test
  void filtrosComAlertaEOrigemFundoDeReservaOrdenacaoEPaginacaoFuncionamSobreDadosMigrados()
      throws Exception {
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

    // Lista geral paginada mostra total 535 (as 18 transferências migradas não aparecem como
    // despesa).
    var paginaInicial = mvc.perform(get("/despesas")).andExpect(status().isOk()).andReturn();
    assertThat(paginaInicial.getResponse().getContentAsString()).contains("535").contains("Página");

    // Aceite FIN-031: filtro "com alerta" + "origem fundo de reserva" sobre os dados migrados.
    FiltroDespesas filtroAceite =
        new FiltroDespesas(null, null, null, null, OrigemRecurso.FUNDO_RESERVA, true, "valor_desc");
    Page<ItemListaDespesa> filtradas = servico.listar(filtroAceite, 0, 50);
    assertThat(filtradas.getContent()).isNotEmpty();
    assertThat(filtradas.getContent())
        .allSatisfy(item -> {
          assertThat(item.despesa().getOrigemRecurso()).isEqualTo(OrigemRecurso.FUNDO_RESERVA);
          assertThat(item.temAlerta()).isTrue();
        });

    // Verifica ordenação decrescente por valor.
    for (int i = 1; i < filtradas.getContent().size(); i++) {
      assertThat(filtradas.getContent().get(i - 1).despesa().getValorTotal())
          .isGreaterThanOrEqualTo(filtradas.getContent().get(i).despesa().getValorTotal());
    }

    // Requisição HTMX devolve só o fragmento #resultados-despesas (sem <html>).
    var htmx =
        mvc.perform(
                get("/despesas")
                    .header("HX-Request", "true")
                    .param("comAlerta", "true")
                    .param("origem", "FUNDO_RESERVA")
                    .param("ordenar", "valor_asc"))
            .andExpect(status().isOk())
            .andReturn();
    String fragmento = htmx.getResponse().getContentAsString();
    assertThat(fragmento).contains("id=\"resultados-despesas\"").doesNotContain("<!doctype html>");

    // Filtro por mês e status.
    FiltroDespesas porMes =
        new FiltroDespesas("2026-01", null, null, StatusDespesa.MIGRADA, null, false, "data_asc");
    Page<ItemListaDespesa> jan2026 = servico.listar(porMes, 0, 25);
    assertThat(jan2026.getContent()).isNotEmpty();
    assertThat(jan2026.getContent())
        .allMatch(i ->
            i.despesa().getCompetencia().getYear() == 2026
                && i.despesa().getCompetencia().getMonthValue() == 1);
  }
}
