package br.com.condominio.financeiro.alerta;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.categoria.CategoriaRepository;
import br.com.condominio.financeiro.cadastro.categoria.GrupoCategoria;
import br.com.condominio.financeiro.cadastro.fornecedor.Fornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorDados;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorRepository;
import br.com.condominio.financeiro.cadastro.fornecedor.SituacaoFornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.TipoFornecedor;
import br.com.condominio.financeiro.despesa.AnexoComprovante;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaDados;
import br.com.condominio.financeiro.despesa.DespesaService;
import br.com.condominio.financeiro.despesa.FormaPagamento;
import br.com.condominio.financeiro.despesa.OrigemRecurso;
import br.com.condominio.financeiro.despesa.TipoComprovante;
import br.com.condominio.financeiro.despesa.TipoGasto;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixo;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixoConfig;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Testes de serviço e tela da FIN-034 (Alerta e AlertaService). */
@AutoConfigureMockMvc
@Import(UsuarioAtualFixoConfig.class)
@Transactional
class AlertaServiceWebTest extends IntegracaoTest {

  @Autowired MockMvc mvc;
  @Autowired AlertaService servico;
  @Autowired AlertaRepository alertas;
  @Autowired DespesaService despesaService;
  @Autowired FornecedorRepository fornecedores;
  @Autowired CategoriaRepository categorias;
  @Autowired UsuarioRepository usuarios;
  @Autowired UsuarioAtualFixo usuarioAtual;
  @Autowired VerificadorPerfil verificador;
  @Autowired Clock clock;

  private Usuario lancador;
  private Usuario financeiro;
  private Usuario revisor;
  private Despesa despesa;

  @BeforeEach
  void prepararBase() {
    lancador =
        usuarios.save(
            Usuario.novo("lanc-alerta@condominio.com", "Lançador Alerta", Perfil.LANCADOR));
    financeiro =
        usuarios.save(
            Usuario.novo("fin-alerta@condominio.com", "Maria Financeiro", Perfil.FINANCEIRO));
    revisor =
        usuarios.save(Usuario.novo("rev-alerta@condominio.com", "João Revisor", Perfil.REVISOR));
    usuarioAtual.definir(lancador);

    Categoria categoria =
        categorias.save(Categoria.nova("Manutenção Alerta", GrupoCategoria.MANUTENCAO, true));
    Fornecedor fornecedor =
        fornecedores.save(
            Fornecedor.novo(
                new FornecedorDados(
                    "Fornecedor Alerta LTDA",
                    "97458533000153",
                    TipoFornecedor.PJ,
                    categoria.getId(),
                    null,
                    SituacaoFornecedor.ATIVO),
                categoria,
                SituacaoFornecedor.ATIVO));

    despesa =
        despesaService.lancar(
            new DespesaDados(
                fornecedor.getId(),
                categoria.getId(),
                null,
                "Reparo bomba hidráulica",
                LocalDate.of(2026, 10, 1),
                "NF-AL-01",
                LocalDate.of(2026, 10, 20),
                1,
                1,
                LocalDate.of(2026, 10, 10),
                LocalDate.of(2026, 10, 10),
                FormaPagamento.BOLETO,
                null,
                OrigemRecurso.SALDO_EM_CONTA,
                new BigDecimal("850.00"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                TipoGasto.EVENTUAL,
                null,
                List.of(
                    AnexoComprovante.deUrlExterna(
                        TipoComprovante.NF, "https://drive.google.com/open?id=al-nf"))));
  }

  @Test
  void avaliarExecutaRegrasSemDuplicarAlertaIgual() {
    RegraAlerta regraFalsa =
        new RegraAlerta() {
          @Override
          public String codigo() {
            return "A01";
          }

          @Override
          public List<AlertaDetectado> avaliar(Despesa d) {
            return List.of(
                new AlertaDetectado("A01", "NF emitida mais de 7 dias depois do pagamento."));
          }
        };

    AlertaService servicoComRegra =
        new AlertaService(alertas, List.of(regraFalsa), usuarios, usuarioAtual, verificador, clock);

    List<Alerta> primeira = servicoComRegra.avaliar(despesa);
    List<Alerta> segunda = servicoComRegra.avaliar(despesa);

    assertThat(primeira).hasSize(1);
    assertThat(segunda).isEmpty();
    assertThat(servico.listarPorDespesa(despesa.getId())).hasSize(1);
  }

  @Test
  void responderAlertaGravaAutorEDataEAlertaRespondidoContinuaVisivel() throws Exception {
    Alerta criado =
        servico
            .registrarSeNovo(despesa, "A01", "NF emitida 10 dias depois do pagamento.")
            .orElseThrow();

    usuarioAtual.definir(financeiro);

    // Abre tela de resposta.
    var telaResposta =
        mvc.perform(get("/alertas/{id}/responder", criado.getId()))
            .andExpect(status().isOk())
            .andReturn();
    assertThat(telaResposta.getResponse().getContentAsString())
        .contains("NF emitida 10 dias depois do pagamento.")
        .contains("Registrar resposta");

    // Envia resposta válida.
    mvc.perform(
            post("/alertas/{id}/responder", criado.getId())
                .param("resposta", "Fornecedor emitiu a nota após compensação do boleto."))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/alertas"));

    Alerta atualizado = servico.buscar(criado.getId());
    assertThat(atualizado.isRespondido()).isTrue();
    assertThat(atualizado.getResposta())
        .isEqualTo("Fornecedor emitiu a nota após compensação do boleto.");
    assertThat(atualizado.getRespondidoPor().getEmail()).isEqualTo("fin-alerta@condominio.com");
    assertThat(atualizado.getRespondidoEm()).isEqualTo(OffsetDateTime.now(clock));

    // Alerta respondido continua visível na listagem geral com autor, data e resposta.
    var listaGeral = mvc.perform(get("/alertas")).andExpect(status().isOk()).andReturn();
    String html = listaGeral.getResponse().getContentAsString();
    assertThat(html)
        .contains("Respondido")
        .contains("Fornecedor emitiu a nota após compensação do boleto.")
        .contains("Maria Financeiro")
        .contains("16/11/2026 12:00");

    // No filtro "apenas pendentes", não aparece mais.
    var listaPendentes =
        mvc.perform(get("/alertas").param("pendentes", "true"))
            .andExpect(status().isOk())
            .andReturn();
    assertThat(listaPendentes.getResponse().getContentAsString())
        .doesNotContain("Fornecedor emitiu a nota após compensação do boleto.");
  }

  @Test
  void respostaEmBrancoMostraErroNoCampo() throws Exception {
    Alerta criado =
        servico.registrarSeNovo(despesa, "A05", "Competência divergente no texto.").orElseThrow();
    usuarioAtual.definir(financeiro);

    var resposta =
        mvc.perform(post("/alertas/{id}/responder", criado.getId()).param("resposta", "   "))
            .andExpect(status().isOk())
            .andReturn();

    assertThat(resposta.getResponse().getContentAsString())
        .contains("Escreva a resposta para este alerta.");
  }

  @Test
  void revisorVeAlertasMasRecebeAcessoNegadoAoResponderEIdInexistenteRetorna404() throws Exception {
    Alerta criado =
        servico.registrarSeNovo(despesa, "A07", "Despesa paga com fundo de reserva.").orElseThrow();
    usuarioAtual.definir(revisor);

    var lista = mvc.perform(get("/alertas")).andExpect(status().isOk()).andReturn();
    assertThat(lista.getResponse().getContentAsString())
        .contains("Despesa paga com fundo de reserva.")
        .doesNotContain("/responder");

    mvc.perform(get("/alertas/{id}/responder", criado.getId())).andExpect(status().isForbidden());
    mvc.perform(post("/alertas/{id}/responder", criado.getId()).param("resposta", "Tentativa"))
        .andExpect(status().isForbidden());

    usuarioAtual.definir(financeiro);
    mvc.perform(get("/alertas/999999/responder")).andExpect(status().isNotFound());
  }
}
