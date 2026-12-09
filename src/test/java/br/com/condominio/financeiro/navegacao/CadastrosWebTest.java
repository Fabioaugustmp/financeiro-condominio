package br.com.condominio.financeiro.navegacao;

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

/** Página Cadastros e menu agrupado no layout (FIN-091). */
@AutoConfigureMockMvc
@Import(UsuarioAtualFixoConfig.class)
class CadastrosWebTest extends IntegracaoTest {

  @Autowired MockMvc mvc;
  @Autowired UsuarioAtualFixo usuarioAtual;

  @Test
  void financeiroVeCadastrosEAdministracao() throws Exception {
    usuarioAtual.definir(Usuario.novo("fin-menu@condominio.com", "Financeiro", Perfil.FINANCEIRO));

    String html = abrir("/cadastros");

    assertThat(html).contains("/cadastros/fornecedores", "/cadastros/alcada", "Administração");
    assertThat(html).contains("/admin/carga", "/espelho", "/cadastros/usuarios");
    assertThat(html).contains("Prestação de contas", "/conciliacao");
  }

  @Test
  void lancadorVeCadastrosSemAdministracaoNemBancoDoFinanceiro() throws Exception {
    usuarioAtual.definir(Usuario.novo("lanc-menu@condominio.com", "Lançador", Perfil.LANCADOR));

    String html = abrir("/cadastros");

    assertThat(html).contains("/cadastros/categorias", "/despesas/nova", "/a-pagar");
    assertThat(html).doesNotContain("Administração", "/admin/carga", "/conciliacao", "/extrato");
  }

  @Test
  void telaDeCadastroMarcaCadastrosComoPaginaAtualNoMenu() throws Exception {
    usuarioAtual.definir(Usuario.novo("sind-menu@condominio.com", "Síndico", Perfil.SINDICO));

    String html = abrir("/cadastros/fornecedores");

    assertThat(html).containsPattern("href=\"/cadastros\"[^>]*aria-current=\"page\"");
  }

  private String abrir(String caminho) throws Exception {
    return mvc.perform(get(caminho))
        .andExpect(status().isOk())
        .andReturn()
        .getResponse()
        .getContentAsString();
  }
}
