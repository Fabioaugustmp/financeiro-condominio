package br.com.condominio.financeiro.espelho;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixo;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixoConfig;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Testes web da FIN-089: tela /espelho restrita ao FINANCEIRO, aviso na tela Início quando há
 * eventos com erro e reenvio de evento em ERRO passando para ENVIADO.
 */
@AutoConfigureMockMvc
@Import(UsuarioAtualFixoConfig.class)
class EspelhoWebTest extends IntegracaoTest {

  @Autowired MockMvc mvc;
  @Autowired EspelhoProperties props;
  @Autowired EspelhoEventoRepository eventos;
  @Autowired FormatadorEspelho formatador;
  @Autowired UsuarioRepository usuarios;
  @Autowired UsuarioAtualFixo usuarioAtual;
  @Autowired Clock clock;
  @Autowired JdbcTemplate jdbc;

  private Long eventoCriadoId;
  private Long usuarioFinId;
  private Long usuarioLancId;
  private ModoEspelho modoOriginal;

  @AfterEach
  void limpar() {
    if (modoOriginal != null) {
      props.setModo(modoOriginal);
    }
    if (eventoCriadoId != null) {
      jdbc.update("DELETE FROM espelho_evento WHERE id = ?", eventoCriadoId);
    }
    if (usuarioFinId != null) {
      jdbc.update("DELETE FROM usuario WHERE id = ?", usuarioFinId);
    }
    if (usuarioLancId != null) {
      jdbc.update("DELETE FROM usuario WHERE id = ?", usuarioLancId);
    }
  }

  @Test
  void exibeAvisoNoInicioRestringeAcessoEReenviaEventoComErroParaEnviado() throws Exception {
    modoOriginal = props.getModo();
    Usuario financeiro =
        usuarios.save(Usuario.novo("fin-089@condominio.com", "Financeiro 089", Perfil.FINANCEIRO));
    Usuario lancador =
        usuarios.save(Usuario.novo("lanc-089@condominio.com", "Lançador 089", Perfil.LANCADOR));
    usuarioFinId = financeiro.getId();
    usuarioLancId = lancador.getId();

    // Cria um evento válido e força estado ERRO (após 5 tentativas).
    List<Object> linha =
        formatador.linhaEntrada(
            OffsetDateTime.now(clock),
            "Assiscon",
            new BigDecimal("1500.00"),
            LocalDate.of(2026, 10, 10),
            "Repasse teste",
            "Pix",
            "Garantidora de Crédito",
            List.of(),
            LocalDate.of(2026, 10, 1));
    EspelhoEvento ev =
        EspelhoEvento.pendente(
            AbaPlanilha.ENTRADAS,
            "ENTRADA",
            999L,
            "E8901",
            OperacaoEspelho.CRIAR,
            SerializadorLinhaEspelho.serializar(linha),
            OffsetDateTime.now(clock));
    for (int i = 0; i < EnviadorEspelho.MAX_TENTATIVAS; i++) {
      ev.registrarFalha(
          "Timeout na API do Google Sheets",
          OffsetDateTime.now(clock),
          EnviadorEspelho.MAX_TENTATIVAS);
    }
    ev = eventos.save(ev);
    eventoCriadoId = ev.getId();
    assertThat(ev.getStatus()).isEqualTo(StatusEspelhoEvento.ERRO);

    // LANCADOR não pode acessar /espelho (403).
    usuarioAtual.definir(lancador);
    mvc.perform(get("/espelho")).andExpect(status().isForbidden());

    // FINANCEIRO vê aviso de erro no Início.
    usuarioAtual.definir(financeiro);
    mvc.perform(get("/"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("Espelho na planilha FinRPP")))
        .andExpect(content().string(containsString("Ver espelho")));

    // FINANCEIRO vê o evento em ERRO com o motivo e o botão Reenviar na tela /espelho.
    mvc.perform(get("/espelho"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("E8901")))
        .andExpect(content().string(containsString("Timeout na API do Google Sheets")))
        .andExpect(content().string(containsString("Reenviar")))
        // FIN-097: rótulos em português, sem os nomes internos dos enums.
        .andExpect(content().string(containsString(">Erro<")))
        .andExpect(content().string(containsString("Criar")))
        .andExpect(content().string(containsString(EnviadorEspelho.MAX_TENTATIVAS + " tentativas")))
        .andExpect(content().string(not(containsString(">ERRO<"))))
        .andExpect(content().string(not(containsString(">CRIAR<"))));

    // Em modo SIMULACAO, clicar em Reenviar recoloca na fila e processa -> ENVIADO!
    props.setModo(ModoEspelho.SIMULACAO);
    mvc.perform(post("/espelho/" + ev.getId() + "/reenviar"))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/espelho"))
        .andExpect(flash().attributeExists("mensagem"));

    EspelhoEvento aposReenvio = eventos.findById(ev.getId()).orElseThrow();
    assertThat(aposReenvio.getStatus()).isEqualTo(StatusEspelhoEvento.ENVIADO);

    // Conferência sob demanda pela tela.
    mvc.perform(post("/espelho/conferir"))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/espelho"))
        .andExpect(flash().attributeExists("mensagem"));
  }
}
