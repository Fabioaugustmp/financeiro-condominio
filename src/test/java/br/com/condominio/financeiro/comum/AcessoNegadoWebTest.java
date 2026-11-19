package br.com.condominio.financeiro.comum;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixo;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixoConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

@AutoConfigureMockMvc
@Import(UsuarioAtualFixoConfig.class)
class AcessoNegadoWebTest extends IntegracaoTest {

  @Autowired MockMvc mvc;
  @Autowired UsuarioAtualFixo usuarioAtual;

  @Test
  void perfilSemPermissaoVeTelaAmigavelComStatus403() throws Exception {
    usuarioAtual.definir(Usuario.novo("lanc-acesso@condominio.com", "Lançador", Perfil.LANCADOR));

    var resultado =
        mvc.perform(get("/teste/acesso-negado")).andExpect(status().isForbidden()).andReturn();

    assertThat(resultado.getResponse().getContentAsString())
        .contains("Seu perfil não pode fazer esta ação.");
  }
}
