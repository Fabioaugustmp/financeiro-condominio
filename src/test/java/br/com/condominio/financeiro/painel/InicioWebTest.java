package br.com.condominio.financeiro.painel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.carga.ImportadorCarga;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixo;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixoConfig;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Testes de integração e web da FIN-062 (Tela Início), incluindo o aceite sobre os dados migrados
 * no mês 10/2026: pago no mês R$ 193.074,81 e fundo de reserva R$ 8.569,55.
 */
@AutoConfigureMockMvc
@Import(UsuarioAtualFixoConfig.class)
class InicioWebTest extends IntegracaoTest {

  @Autowired MockMvc mvc;
  @Autowired InicioService inicioService;
  @Autowired List<ImportadorCarga> importadores;
  @Autowired UsuarioRepository usuarios;
  @Autowired UsuarioAtualFixo usuarioAtual;
  @Autowired JdbcTemplate jdbc;

  @Test
  @Transactional
  void exibeNumerosExatosDeOutubro2026SobreDadosMigradosEPendenciasPorPerfil() throws Exception {
    assumeTrue(
        Files.exists(Path.of("dados", "despesas_migradas.csv")),
        "dados/despesas_migradas.csv não está no disco.");

    jdbc.execute("DELETE FROM alerta");
    jdbc.execute("DELETE FROM comprovante");
    jdbc.execute("DELETE FROM lancamento_extrato");
    jdbc.execute("DELETE FROM aprovacao");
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

    Usuario financeiro =
        usuarios.save(Usuario.novo("fin-062@condominio.com", "Financeiro 062", Perfil.FINANCEIRO));
    Usuario lancador =
        usuarios.save(Usuario.novo("lanc-062@condominio.com", "Lançador 062", Perfil.LANCADOR));
    Usuario revisor =
        usuarios.save(Usuario.novo("rev-062@condominio.com", "Revisor 062", Perfil.REVISOR));

    usuarioAtual.definir(financeiro);

    PainelInicio painel = inicioService.montar(YearMonth.of(2026, 10));
    assertThat(painel.pagoNoMes()).isEqualByComparingTo("193074.81");
    assertThat(painel.pagoMesAnterior()).isEqualByComparingTo("189873.69");
    assertThat(painel.comparacaoMesAnterior()).isEqualTo("R$ 3.201,12 acima de setembro");
    assertThat(painel.pagoFundoReservaMes()).isEqualByComparingTo("8569.55");
    assertThat(painel.percentualFundoReservaMes()).isEqualByComparingTo("4.4");
    assertThat(painel.pagoFundoReserva12Meses()).isEqualByComparingTo("153839.01");
    assertThat(painel.gastosPorCategoria()).isNotEmpty();
    assertThat(painel.gastosPorCategoria().get(0).categoriaNome())
        .isEqualTo("Mão de obra terceirizada");
    assertThat(painel.gastosPorCategoria().get(0).valor()).isEqualByComparingTo("58093.01");

    // Tela Início para FINANCEIRO em 10/2026
    mvc.perform(get("/").param("mes", "2026-10"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("Outubro/2026")))
        .andExpect(content().string(containsString("R$ 193.074,81")))
        .andExpect(content().string(containsString("R$ 3.201,12 acima de setembro")))
        .andExpect(content().string(containsString("R$ 8.569,55")))
        .andExpect(content().string(containsString("4,4% do total pago")))
        .andExpect(content().string(containsString("R$ 153.839,01")))
        .andExpect(content().string(containsString("Aguardando sua aprovação")))
        .andExpect(content().string(containsString("Saídas do banco sem lançamento")))
        .andExpect(content().string(containsString("Mão de obra terceirizada")))
        .andExpect(content().string(containsString("R$ 58.093,01")))
        .andExpect(content().string(containsString("New Line Segurança")))
        .andExpect(content().string(containsString("23 de 36")))
        // FIN-092: total das categorias, resto somado e total das parcelas
        .andExpect(content().string(containsString("categorias somam")))
        .andExpect(content().string(containsString("compromisso")))
        .andExpect(content().string(containsString("aria-label=\"Mês anterior\"")));

    // LANCADOR vê "Aprovadas para pagar"
    usuarioAtual.definir(lancador);
    mvc.perform(get("/").param("mes", "2026-10"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("Aprovadas para pagar")))
        .andExpect(content().string(containsString("Alertas sem resposta")));

    // REVISOR vê "Fechamentos para assinar"
    usuarioAtual.definir(revisor);
    mvc.perform(get("/").param("mes", "2026-10"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("Fechamentos para assinar")));
  }
}
