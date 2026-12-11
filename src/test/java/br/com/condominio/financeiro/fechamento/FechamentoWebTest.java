package br.com.condominio.financeiro.fechamento;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.cadastro.conta.Conta;
import br.com.condominio.financeiro.cadastro.conta.ContaDados;
import br.com.condominio.financeiro.cadastro.conta.ContaRepository;
import br.com.condominio.financeiro.cadastro.conta.TipoConta;
import br.com.condominio.financeiro.extrato.ImportacaoExtratoService;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixo;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixoConfig;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Testes web da FIN-059: acesso por perfil na tela /fechamento e fluxo de fechar + assinar. */
@AutoConfigureMockMvc
@Import(UsuarioAtualFixoConfig.class)
@Transactional
class FechamentoWebTest extends IntegracaoTest {

  @Autowired MockMvc mvc;
  @Autowired ImportacaoExtratoService importacaoService;
  @Autowired ContaRepository contas;
  @Autowired UsuarioRepository usuarios;
  @Autowired UsuarioAtualFixo usuarioAtual;
  @Autowired JdbcTemplate jdbc;

  private Usuario lancador;
  private Usuario sindico;
  private Usuario financeiro;
  private Usuario revisor;

  @BeforeEach
  void preparar() {
    jdbc.execute("DELETE FROM fechamento");
    jdbc.execute("DELETE FROM alerta");
    jdbc.execute("DELETE FROM lancamento_extrato");
    jdbc.execute("DELETE FROM importacao_extrato");
    jdbc.execute("DELETE FROM comprovante");
    jdbc.execute("DELETE FROM transferencia_interna");
    jdbc.execute("DELETE FROM entrada");
    jdbc.execute("DELETE FROM despesa");
    jdbc.execute("DELETE FROM conta");

    lancador = usuarios.save(Usuario.novo("lanc-059@condominio.com", "Lançador", Perfil.LANCADOR));
    sindico = usuarios.save(Usuario.novo("sind-059@condominio.com", "Síndico", Perfil.SINDICO));
    financeiro =
        usuarios.save(Usuario.novo("fin-059@condominio.com", "Financeiro", Perfil.FINANCEIRO));
    revisor = usuarios.save(Usuario.novo("rev-059@condominio.com", "Revisor", Perfil.REVISOR));
    contas.save(
        Conta.nova(
            new ContaDados(
                "Sicoob FIN059",
                "Sicoob",
                "4340",
                "59001-1",
                TipoConta.CORRENTE,
                new BigDecimal("1000.00"),
                LocalDate.of(2025, 1, 1))));
  }

  @Test
  void controlaAcessoPorPerfilEExecutaFechamentoEAssinaturaPelaTela() throws Exception {
    // LANCADOR e SINDICO não podem acessar /fechamento (403).
    usuarioAtual.definir(lancador);
    mvc.perform(get("/fechamento")).andExpect(status().isForbidden());
    usuarioAtual.definir(sindico);
    mvc.perform(get("/fechamento")).andExpect(status().isForbidden());

    // FINANCEIRO e REVISOR acessam.
    usuarioAtual.definir(financeiro);
    mvc.perform(get("/fechamento").param("mes", "2026-10"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("Checklist do mês")))
        .andExpect(content().string(containsString("Fechar o mês")))
        // FIN-097: título com o nome do mês e a assinatura do revisor sempre visível.
        .andExpect(content().string(containsString("Fechamento de Outubro/2026")))
        .andExpect(content().string(containsString("Assinatura do revisor")))
        .andExpect(content().string(containsString("Aguardando fechamento")));

    // Importa OFX sem movimentação cobrindo 10/2026 com saldo 1000.00 -> checklist verde.
    String ofx =
        """
        OFXHEADER:100
        DATA:OFXSGML
        CHARSET:1252
        <OFX>
        <BANKMSGSRSV1><STMTTRNRS><STMTRS>
        <BANKACCTFROM><ACCTID>59001-1</ACCTID></BANKACCTFROM>
        <BANKTRANLIST>
        <DTSTART>20261001
        <DTEND>20261031
        </BANKTRANLIST>
        <LEDGERBAL><BALAMT>1000.00<DTASOF>20261031</LEDGERBAL>
        </STMTRS></STMTTRNRS></BANKMSGSRSV1>
        </OFX>
        """;
    importacaoService.importar("out-59.ofx", ofx.getBytes(StandardCharsets.ISO_8859_1), null);

    // REVISOR não pode POST /fechamento/fechar (403).
    usuarioAtual.definir(revisor);
    mvc.perform(post("/fechamento/fechar").param("mes", "2026-10"))
        .andExpect(status().isForbidden());

    // FINANCEIRO fecha o mês pela tela.
    usuarioAtual.definir(financeiro);
    mvc.perform(post("/fechamento/fechar").param("mes", "2026-10").param("observacoes", "OK"))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/fechamento?mes=2026-10"))
        .andExpect(flash().attributeExists("mensagem"));

    // FINANCEIRO não pode assinar (403).
    mvc.perform(post("/fechamento/assinar").param("mes", "2026-10"))
        .andExpect(status().isForbidden());

    // REVISOR vê botão Assinar fechamento e assina.
    usuarioAtual.definir(revisor);
    mvc.perform(get("/fechamento").param("mes", "2026-10"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("Assinar fechamento")));

    mvc.perform(
            post("/fechamento/assinar").param("mes", "2026-10").param("observacoes", "Aprovado"))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/fechamento?mes=2026-10"))
        .andExpect(flash().attributeExists("mensagem"));

    mvc.perform(get("/fechamento").param("mes", "2026-10"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("disponível no painel público")));
  }
}
