package br.com.condominio.financeiro.cadastro.contrato;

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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Teste de aceite final da FIN-016: após a carga das despesas migradas, a ficha do contrato de
 * monitoramento mostra "22 de 36", próxima parcela "23 de 36" e as despesas ligadas.
 */
@AutoConfigureMockMvc
@Import(UsuarioAtualFixoConfig.class)
@Transactional
class ContratoFichaWebTest extends IntegracaoTest {

  @Autowired MockMvc mvc;
  @Autowired List<ImportadorCarga> importadores;
  @Autowired ContratoRepository contratos;
  @Autowired ContratoService servico;
  @Autowired UsuarioAtualFixo usuarioAtual;
  @Autowired JdbcTemplate jdbc;

  @Test
  void fichaMostra22De36ParaOContratoDeMonitoramentoAposCargaDasDespesas() throws Exception {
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

    usuarioAtual.definir(Usuario.novo("rev-ficha@condominio.com", "Revisor", Perfil.REVISOR));

    Contrato monitoramento =
        contratos.findAllByOrderByObjetoAsc().stream()
            .filter(c -> c.getObjeto().contains("Serviço de segurança e monitoramento"))
            .findFirst()
            .orElseThrow();

    FichaContrato ficha = servico.ficha(monitoramento.getId());
    assertThat(ficha.parcelasPagas()).isEqualTo(22);
    assertThat(ficha.proximaParcela()).isEqualTo(23);
    assertThat(ficha.resumoParcelas()).isEqualTo("22 de 36");
    assertThat(ficha.despesas()).isNotEmpty();

    var resposta =
        mvc.perform(get("/cadastros/contratos/{id}", monitoramento.getId()))
            .andExpect(status().isOk())
            .andReturn();
    String html = resposta.getResponse().getContentAsString();
    assertThat(html)
        .contains("22 de 36")
        .contains("23 de 36")
        .contains("D0533")
        .contains("New Line Segurança");

    // FIN-095: ao editar, as datas voltam no formato do <input type="date"> (antes saía "10/5/26"
    // e o campo aparecia vazio).
    if (monitoramento.getInicio() != null) {
      usuarioAtual.definir(
          Usuario.novo("fin-ficha@condominio.com", "Financeiro", Perfil.FINANCEIRO));
      var edicao =
          mvc.perform(get("/cadastros/contratos/{id}/editar", monitoramento.getId()))
              .andExpect(status().isOk())
              .andReturn();
      assertThat(edicao.getResponse().getContentAsString())
          .contains("value=\"" + monitoramento.getInicio() + "\"");
      usuarioAtual.definir(Usuario.novo("rev-ficha@condominio.com", "Revisor", Perfil.REVISOR));
    }

    // Contrato da Guardia mostra último reajuste observado (66.675,00 -> 73.211,08).
    Contrato guardia =
        contratos.findAllByOrderByObjetoAsc().stream()
            .filter(c -> c.getObjeto().contains("Mão de obra terceirizada"))
            .findFirst()
            .orElseThrow();
    FichaContrato fichaGuardia = servico.ficha(guardia.getId());
    assertThat(fichaGuardia.resumoParcelas()).isEqualTo("Recorrente");
    assertThat(fichaGuardia.ultimoReajuste()).contains("66.675,00").contains("73.211,08");
  }
}
