package br.com.condominio.financeiro.despesa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.alerta.AlertaService;
import br.com.condominio.financeiro.armazenamento.ArquivoEnviado;
import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.categoria.CategoriaRepository;
import br.com.condominio.financeiro.cadastro.categoria.GrupoCategoria;
import br.com.condominio.financeiro.cadastro.fornecedor.Fornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorDados;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorRepository;
import br.com.condominio.financeiro.cadastro.fornecedor.SituacaoFornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.TipoFornecedor;
import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixo;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixoConfig;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Testes da FIN-033: cancelamento com motivo obrigatório para despesas LANCADA ou RECUSADA; despesa
 * cancelada some das filas pendentes e permanece buscável com status Cancelada.
 */
@AutoConfigureMockMvc
@Import(UsuarioAtualFixoConfig.class)
@Transactional
class CancelamentoDespesaWebTest extends IntegracaoTest {

  private static final byte[] PDF = "%PDF-1.4\n% fin033\n".getBytes(StandardCharsets.US_ASCII);

  @Autowired MockMvc mvc;
  @Autowired DespesaService servico;
  @Autowired AlertaService alertaService;
  @Autowired FornecedorRepository fornecedores;
  @Autowired CategoriaRepository categorias;
  @Autowired UsuarioRepository usuarios;
  @Autowired UsuarioAtualFixo usuarioAtual;
  @Autowired JdbcTemplate jdbc;

  @PersistenceContext EntityManager em;

  private Usuario lancador;
  private Usuario financeiro;
  private Fornecedor fornecedor;
  private Categoria categoria;

  @BeforeEach
  void preparar() {
    lancador = usuarios.save(Usuario.novo("lanc-033@condominio.com", "Lançador", Perfil.LANCADOR));
    financeiro =
        usuarios.save(Usuario.novo("fin-033@condominio.com", "Financeiro", Perfil.FINANCEIRO));
    usuarioAtual.definir(lancador);
    categoria =
        categorias.save(Categoria.nova("Categoria FIN033", GrupoCategoria.MANUTENCAO, false));
    fornecedor =
        fornecedores.save(
            Fornecedor.novo(
                new FornecedorDados(
                    "Fornecedor FIN033 LTDA",
                    "97458533000153",
                    TipoFornecedor.PJ,
                    categoria.getId(),
                    null,
                    SituacaoFornecedor.ATIVO),
                categoria,
                SituacaoFornecedor.ATIVO));
  }

  @Test
  void cancelarDespesaLancadaComMotivoSomeDaFilaDeAlertasEContinuaNaBusca() throws Exception {
    Despesa despesa = lancarDespesa("NF-033-1", "Serviço referente a 01/2026 no salão");
    // Alerta A05 gerado para a competência 03/2026 com "01/2026" na descrição.
    assertThat(alertaService.listar(true))
        .anyMatch(a -> a.getDespesa().getId().equals(despesa.getId()));

    // Na ficha, LANCADOR vê o formulário de cancelamento.
    var fichaAntes =
        mvc.perform(get("/despesas/{id}", despesa.getId())).andExpect(status().isOk()).andReturn();
    assertThat(fichaAntes.getResponse().getContentAsString()).contains("Cancelar despesa");

    // Motivo em branco retorna erro sem cancelar.
    mvc.perform(post("/despesas/{id}/cancelar", despesa.getId()).param("motivo", "   "))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/despesas/" + despesa.getId()))
        .andExpect(flash().attributeExists("erro"));
    assertThat(servico.buscar(despesa.getId()).getStatus()).isEqualTo(StatusDespesa.LANCADA);

    // Cancelamento com motivo válido.
    mvc.perform(
            post("/despesas/{id}/cancelar", despesa.getId())
                .param("motivo", "Lançada com fornecedor incorreto."))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/despesas/" + despesa.getId()))
        .andExpect(flash().attributeExists("mensagem"));

    Despesa cancelada = servico.buscar(despesa.getId());
    assertThat(cancelada.getStatus()).isEqualTo(StatusDespesa.CANCELADA);
    assertThat(cancelada.getMotivoCancelamento()).isEqualTo("Lançada com fornecedor incorreto.");

    // Some da fila de alertas pendentes.
    assertThat(alertaService.listar(true))
        .noneMatch(a -> a.getDespesa().getId().equals(despesa.getId()));

    // Continua na busca de despesas com status Cancelada e exibe motivo na ficha.
    var busca =
        mvc.perform(get("/despesas").param("status", "CANCELADA"))
            .andExpect(status().isOk())
            .andReturn();
    assertThat(busca.getResponse().getContentAsString())
        .contains(despesa.getCodigo())
        .contains("Cancelada");

    var fichaDepois =
        mvc.perform(get("/despesas/{id}", despesa.getId())).andExpect(status().isOk()).andReturn();
    assertThat(fichaDepois.getResponse().getContentAsString())
        .contains("Lançada com fornecedor incorreto.")
        .doesNotContain("Confirmar cancelamento");
  }

  @Test
  void cancelarDespesaRecusadaEhPermitidoPeloFinanceiro() {
    Despesa despesa = lancarDespesa("NF-033-2", "Serviço de pintura");
    em.flush();
    jdbc.update("UPDATE despesa SET status = 'RECUSADA' WHERE id = ?", despesa.getId());
    em.clear();

    usuarioAtual.definir(financeiro);
    Despesa cancelada = servico.cancelar(despesa.getId(), "Substituída por novo orçamento.");
    assertThat(cancelada.getStatus()).isEqualTo(StatusDespesa.CANCELADA);
    assertThat(cancelada.getMotivoCancelamento()).isEqualTo("Substituída por novo orçamento.");
  }

  @Test
  void naoPermiteCancelarDespesaAprovadaOuMigradaNemPorPerfilSemPermissao() throws Exception {
    Despesa aprovada = lancarDespesa("NF-033-3", "Serviço aprovado");
    em.flush();
    jdbc.update("UPDATE despesa SET status = 'APROVADA' WHERE id = ?", aprovada.getId());
    em.clear();

    assertThatThrownBy(() -> servico.cancelar(aprovada.getId(), "Tentativa indevida"))
        .isInstanceOf(CampoInvalidoException.class)
        .hasMessageContaining("Lançada ou Recusada");

    Despesa lancada = lancarDespesa("NF-033-4", "Serviço lançado");
    usuarioAtual.definir(Usuario.novo("rev-033@condominio.com", "Revisor", Perfil.REVISOR));
    mvc.perform(post("/despesas/{id}/cancelar", lancada.getId()).param("motivo", "Sem permissão"))
        .andExpect(status().isForbidden());

    usuarioAtual.definir(Usuario.novo("sind-033@condominio.com", "Síndico", Perfil.SINDICO));
    mvc.perform(post("/despesas/{id}/cancelar", lancada.getId()).param("motivo", "Sem permissão"))
        .andExpect(status().isForbidden());
  }

  private Despesa lancarDespesa(String nf, String descricao) {
    return servico.lancar(
        new DespesaDados(
            fornecedor.getId(),
            categoria.getId(),
            null,
            descricao,
            LocalDate.of(2026, 3, 1),
            nf,
            LocalDate.of(2026, 3, 2),
            1,
            1,
            LocalDate.of(2026, 3, 10),
            null,
            FormaPagamento.PIX,
            null,
            OrigemRecurso.PREVISAO_ORCAMENTARIA,
            new BigDecimal("450.00"),
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            TipoGasto.EVENTUAL,
            null,
            List.of(
                new AnexoComprovante(
                    TipoComprovante.NF, new ArquivoEnviado("nf.pdf", PDF), null))));
  }
}
