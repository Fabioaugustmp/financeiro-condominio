package br.com.condominio.financeiro.cadastro.alcada;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixo;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixoConfig;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** A tela de alçada com uma alçada vigente dava erro 500 ao montar os números do painel. */
@AutoConfigureMockMvc
@Import(UsuarioAtualFixoConfig.class)
@Transactional
class AlcadaWebTest extends IntegracaoTest {

  @Autowired MockMvc mvc;
  @Autowired AlcadaService servico;
  @Autowired UsuarioAtualFixo usuarioAtual;

  @Test
  void telaMostraAlcadaVigenteComValoresEData() throws Exception {
    usuarioAtual.definir(
        Usuario.novo("fin-alcada-web@condominio.com", "Financeiro", Perfil.FINANCEIRO));
    servico.novaAlcada(
        new BigDecimal("2000.00"), new BigDecimal("20000.00"), LocalDate.of(2032, 1, 1), null);

    String html =
        mvc.perform(get("/cadastros/alcada"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();

    assertThat(html).contains("R$ 2.000,00");
    assertThat(html).contains("R$ 20.000,00");
    assertThat(html).contains("Vigente desde 01/01/2032");
  }
}
