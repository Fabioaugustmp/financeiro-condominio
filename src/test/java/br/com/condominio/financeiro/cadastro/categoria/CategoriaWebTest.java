package br.com.condominio.financeiro.cadastro.categoria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixo;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixoConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

@AutoConfigureMockMvc
@Import(UsuarioAtualFixoConfig.class)
class CategoriaWebTest extends IntegracaoTest {

  @Autowired MockMvc mvc;
  @Autowired UsuarioAtualFixo usuarioAtual;

  @BeforeEach
  void semPerfilDefinido() {
    usuarioAtual.limpar();
  }

  @Test
  void lancadorVeAListaSemBotaoNovaEAGravacaoDaNegada() throws Exception {
    usuarioAtual.definir(Usuario.novo("lanc-cat-web@condominio.com", "Lançador", Perfil.LANCADOR));

    var lista = mvc.perform(get("/cadastros/categorias")).andExpect(status().isOk()).andReturn();
    assertThat(lista.getResponse().getContentAsString()).doesNotContain("Nova categoria");

    mvc.perform(
            post("/cadastros/categorias")
                .param("nome", "Tentativa do lançador")
                .param("grupo", "ORDINARIA"))
        .andExpect(status().isForbidden());
  }

  @Test
  void financeiroRecebeErroNoCampoNomeQuandoJaExiste() throws Exception {
    usuarioAtual.definir(
        Usuario.novo("fin-cat-web@condominio.com", "Financeiro", Perfil.FINANCEIRO));
    mvc.perform(
            post("/cadastros/categorias").param("nome", "Vigilância").param("grupo", "MANUTENCAO"))
        .andExpect(status().is3xxRedirection());

    var resposta =
        mvc.perform(
                post("/cadastros/categorias")
                    .param("nome", "vigilância")
                    .param("grupo", "MANUTENCAO"))
            .andExpect(status().isOk())
            .andReturn();

    assertThat(resposta.getResponse().getContentAsString())
        .contains("Já existe uma categoria com este nome.");
  }

  @Test
  void financeiroCadastraERedirecionaParaALista() throws Exception {
    usuarioAtual.definir(
        Usuario.novo("fin-cat-web2@condominio.com", "Financeiro", Perfil.FINANCEIRO));

    mvc.perform(
            post("/cadastros/categorias")
                .param("nome", "Reforma da fachada")
                .param("grupo", "OBRA"))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/cadastros/categorias"));
  }
}
