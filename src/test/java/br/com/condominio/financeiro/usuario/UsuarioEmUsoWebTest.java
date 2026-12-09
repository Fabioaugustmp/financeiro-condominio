package br.com.condominio.financeiro.usuario;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.condominio.financeiro.IntegracaoTest;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

/** Testa o seletor provisório restrito ao perfil {@code local} (FIN-009, FIN-075). */
@AutoConfigureMockMvc
@ActiveProfiles({"test", "local"})
@Transactional
class UsuarioEmUsoWebTest extends IntegracaoTest {

  @Autowired MockMvc mvc;
  @Autowired UsuarioRepository usuarios;

  @Test
  void telaInternaSemUsuarioAutenticadoRedirecionaParaLogin() throws Exception {
    mvc.perform(get("/")).andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/login"));
  }

  @Test
  void escolherUsuarioTrocaOUsuarioExibidoNoCabecalho() throws Exception {
    Usuario lancador =
        usuarios.saveAndFlush(
            Usuario.novo("lanc-web@condominio.com", "Lançador Teste", Perfil.LANCADOR));
    Usuario financeiro =
        usuarios.saveAndFlush(
            Usuario.novo("fin-web@condominio.com", "Financeiro Teste", Perfil.FINANCEIRO));
    MockHttpSession sessao = new MockHttpSession();

    mvc.perform(
            post("/usuario-em-uso")
                .with(csrf())
                .session(sessao)
                .param("usuarioId", lancador.getId().toString()))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/"));
    assertThat(selecionado(mvc.perform(get("/").session(sessao)).andReturn()))
        .isEqualTo(lancador.getId());

    mvc.perform(
        post("/usuario-em-uso")
            .with(csrf())
            .session(sessao)
            .param("usuarioId", financeiro.getId().toString()));
    assertThat(selecionado(mvc.perform(get("/").session(sessao)).andReturn()))
        .isEqualTo(financeiro.getId());
  }

  @Test
  void usuarioInativoNaoPodeSerEscolhido() throws Exception {
    Usuario inativo = Usuario.novo("inativo-web@condominio.com", "Inativo", Perfil.REVISOR);
    inativo.desativar();
    usuarios.saveAndFlush(inativo);
    MockHttpSession sessao = new MockHttpSession();

    mvc.perform(
            post("/usuario-em-uso")
                .with(csrf())
                .session(sessao)
                .param("usuarioId", inativo.getId().toString()))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/escolher-usuario"));
    mvc.perform(get("/").session(sessao))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/login"));
  }

  /** Id do usuário marcado como selecionado no seletor do cabeçalho. */
  private static Long selecionado(MvcResult resultado) throws Exception {
    var padrao = Pattern.compile("value=\"(\\d+)\"[^>]*selected");
    var casamento = padrao.matcher(resultado.getResponse().getContentAsString());
    assertThat(casamento.find()).as("opção selecionada no seletor").isTrue();
    return Long.valueOf(casamento.group(1));
  }
}
