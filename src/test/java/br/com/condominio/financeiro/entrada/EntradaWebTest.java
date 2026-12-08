package br.com.condominio.financeiro.entrada;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.cadastro.conta.Conta;
import br.com.condominio.financeiro.cadastro.conta.ContaDados;
import br.com.condominio.financeiro.cadastro.conta.ContaRepository;
import br.com.condominio.financeiro.cadastro.conta.TipoConta;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Testes da FIN-046: lançamento e listagem de entradas; adiantamento da garantidora de R$ 10.000,00
 * aparece destacado como dívida e não soma como receita.
 */
@AutoConfigureMockMvc
@Import(UsuarioAtualFixoConfig.class)
@Transactional
class EntradaWebTest extends IntegracaoTest {

  private static final byte[] PDF = "%PDF-1.4\n% fin046\n".getBytes(StandardCharsets.US_ASCII);

  @Autowired MockMvc mvc;
  @Autowired EntradaService servico;
  @Autowired ContaRepository contas;
  @Autowired UsuarioRepository usuarios;
  @Autowired UsuarioAtualFixo usuarioAtual;

  private Usuario lancador;
  private Usuario financeiro;
  private Conta conta;

  @BeforeEach
  void preparar() {
    lancador = usuarios.save(Usuario.novo("lanc-046@condominio.com", "Lançador", Perfil.LANCADOR));
    financeiro =
        usuarios.save(Usuario.novo("fin-046@condominio.com", "Financeiro", Perfil.FINANCEIRO));
    conta =
        contas.save(
            Conta.nova(
                new ContaDados(
                    "Sicoob FIN046",
                    "Sicoob",
                    "4340",
                    "11111-1",
                    TipoConta.CORRENTE,
                    new BigDecimal("5000.00"),
                    LocalDate.of(2025, 1, 1))));
  }

  @Test
  void adiantamentoDeDezMilApareceComoDividaENaoComoReceita() throws Exception {
    // FINANCEIRO não pode lançar entrada, mas pode consultar a lista.
    usuarioAtual.definir(financeiro);
    mvc.perform(get("/entradas/nova")).andExpect(status().isForbidden());

    // LANCADOR lança um adiantamento da garantidora de R$ 10.000,00 com comprovante PDF.
    usuarioAtual.definir(lancador);
    MockMultipartFile pdf =
        new MockMultipartFile("comprovante", "adiantamento.pdf", "application/pdf", PDF);
    mvc.perform(
            multipart("/entradas")
                .file(pdf)
                .param("data", "2026-10-05")
                .param("competencia", "2026-10")
                .param("contaId", conta.getId().toString())
                .param("pagante", "Assiscon Garantidora")
                .param("formaRecebimento", "TED")
                .param("origem", "GARANTIDORA_ADIANTAMENTO")
                .param("descricao", "Adiantamento emergencial garantidora")
                .param("valor", "10000.00"))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/entradas"));

    // Lança também uma receita real de R$ 250,00 (reserva de área comum).
    servico.lancar(
        new EntradaDados(
            LocalDate.of(2026, 10, 6),
            conta.getId(),
            "PJ Bank Pagamentos",
            FormaRecebimento.PIX,
            OrigemEntrada.RESERVA_AREA_COMUM,
            "Reserva de churrasqueira",
            new BigDecimal("250.00"),
            LocalDate.of(2026, 10, 1),
            null));

    ResumoEntradas resumo = servico.listar(LocalDate.of(2026, 10, 1));
    assertThat(resumo.entradas()).hasSize(2);
    assertThat(resumo.totalReceitas()).isEqualByComparingTo("250.00");
    assertThat(resumo.totalDividas()).isEqualByComparingTo("10000.00");
    assertThat(resumo.totalGeral()).isEqualByComparingTo("10250.00");

    // Na tela, FINANCEIRO vê a separação clara de Receitas (R$ 250,00) e Dívida (R$ 10.000,00).
    usuarioAtual.definir(financeiro);
    var pagina =
        mvc.perform(get("/entradas").param("mes", "2026-10"))
            .andExpect(status().isOk())
            .andReturn();
    assertThat(pagina.getResponse().getContentAsString())
        .contains("R$ 250,00")
        .contains("R$ 10.000,00")
        .contains("Dívida")
        .contains("Assiscon Garantidora");

    // Verifica comprovante salvo e edição em mês aberto.
    Entrada adiantamento =
        resumo.entradas().stream().filter(Entrada::isDivida).findFirst().orElseThrow();
    assertThat(servico.listarComprovantes(adiantamento.getId())).hasSize(1);

    usuarioAtual.definir(lancador);
    Entrada alterada =
        servico.alterar(
            adiantamento.getId(),
            new EntradaDados(
                LocalDate.of(2026, 10, 5),
                conta.getId(),
                "Assiscon Garantidora S/A",
                FormaRecebimento.TED,
                OrigemEntrada.GARANTIDORA_ADIANTAMENTO,
                "Adiantamento emergencial garantidora (ajustado)",
                new BigDecimal("10000.00"),
                LocalDate.of(2026, 10, 1),
                null));
    assertThat(alterada.getPagante()).isEqualTo("Assiscon Garantidora S/A");
  }
}
