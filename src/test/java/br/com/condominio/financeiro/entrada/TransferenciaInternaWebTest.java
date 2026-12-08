package br.com.condominio.financeiro.entrada;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.cadastro.conta.Conta;
import br.com.condominio.financeiro.cadastro.conta.ContaDados;
import br.com.condominio.financeiro.cadastro.conta.ContaRepository;
import br.com.condominio.financeiro.cadastro.conta.TipoConta;
import br.com.condominio.financeiro.comum.CampoInvalidoException;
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
 * Testes da FIN-047: transferência interna entre duas contas com registro separado da tarifa
 * (resgate de R$ 13.567,00 com tarifa de R$ 268,66).
 */
@AutoConfigureMockMvc
@Import(UsuarioAtualFixoConfig.class)
@Transactional
class TransferenciaInternaWebTest extends IntegracaoTest {

  private static final byte[] PDF = "%PDF-1.4\n% fin047\n".getBytes(StandardCharsets.US_ASCII);

  @Autowired MockMvc mvc;
  @Autowired TransferenciaInternaService servico;
  @Autowired ContaRepository contas;
  @Autowired UsuarioRepository usuarios;
  @Autowired UsuarioAtualFixo usuarioAtual;

  private Usuario lancador;
  private Usuario financeiro;
  private Conta contaCorrente;
  private Conta contaFundo;

  @BeforeEach
  void preparar() {
    lancador = usuarios.save(Usuario.novo("lanc-047@condominio.com", "Lançador", Perfil.LANCADOR));
    financeiro =
        usuarios.save(Usuario.novo("fin-047@condominio.com", "Financeiro", Perfil.FINANCEIRO));
    contaCorrente =
        contas.save(
            Conta.nova(
                new ContaDados(
                    "Sicoob Corrente FIN047",
                    "Sicoob",
                    "4340",
                    "22222-1",
                    TipoConta.CORRENTE,
                    new BigDecimal("20000.00"),
                    LocalDate.of(2025, 1, 1))));
    contaFundo =
        contas.save(
            Conta.nova(
                new ContaDados(
                    "RDC Fundo Reserva FIN047",
                    "Sicoob",
                    "4340",
                    "22222-2",
                    TipoConta.APLICACAO_FUNDO_RESERVA,
                    new BigDecimal("50000.00"),
                    LocalDate.of(2025, 1, 1))));
  }

  @Test
  void resgateComTarifaRegistraDuasContasETarifaSeparadamente() throws Exception {
    usuarioAtual.definir(financeiro);
    mvc.perform(get("/transferencias/nova")).andExpect(status().isForbidden());

    usuarioAtual.definir(lancador);
    MockMultipartFile pdf =
        new MockMultipartFile("comprovante", "resgate.pdf", "application/pdf", PDF);
    mvc.perform(
            multipart("/transferencias")
                .file(pdf)
                .param("data", "2026-10-10")
                .param("competencia", "2026-10")
                .param("contaOrigemId", contaFundo.getId().toString())
                .param("contaDestinoId", contaCorrente.getId().toString())
                .param("valor", "13567.00")
                .param("tarifa", "268.66")
                .param("motivo", "Resgate fundo de reserva obra fachada"))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/transferencias"));

    var lista = servico.listar(LocalDate.of(2026, 10, 1));
    assertThat(lista).hasSize(1);
    TransferenciaInterna resgate = lista.get(0);
    assertThat(resgate.getContaOrigem().getId()).isEqualTo(contaFundo.getId());
    assertThat(resgate.getContaDestino().getId()).isEqualTo(contaCorrente.getId());
    assertThat(resgate.getValor()).isEqualByComparingTo("13567.00");
    assertThat(resgate.getTarifa()).isEqualByComparingTo("268.66");
    assertThat(resgate.valorBruto()).isEqualByComparingTo("13835.66");
    assertThat(resgate.isResgateFundo()).isTrue();
    assertThat(servico.listarComprovantes(resgate.getId())).hasSize(1);

    // Mesma conta origem e destino é recusada.
    assertThatThrownBy(() ->
            servico.registrar(
                new TransferenciaDados(
                    LocalDate.of(2026, 10, 11),
                    LocalDate.of(2026, 10, 1),
                    contaCorrente.getId(),
                    contaCorrente.getId(),
                    new BigDecimal("100.00"),
                    BigDecimal.ZERO,
                    "Inválida",
                    null)))
        .isInstanceOf(CampoInvalidoException.class)
        .hasMessageContaining("diferente");

    usuarioAtual.definir(financeiro);
    var pagina =
        mvc.perform(get("/transferencias").param("mes", "2026-10"))
            .andExpect(status().isOk())
            .andReturn();
    assertThat(pagina.getResponse().getContentAsString())
        .contains("R$ 13.567,00")
        .contains("R$ 268,66")
        .contains("R$ 13.835,66");

    assertThat(servico.listar(null)).hasSize(1);
    assertThat(servico.listarContas()).hasSizeGreaterThanOrEqualTo(2);

    // Demais validações do serviço.
    usuarioAtual.definir(lancador);
    assertThatThrownBy(() ->
            servico.registrar(
                new TransferenciaDados(
                    null,
                    LocalDate.of(2026, 10, 1),
                    contaCorrente.getId(),
                    contaFundo.getId(),
                    new BigDecimal("100.00"),
                    BigDecimal.ZERO,
                    "Sem data",
                    null)))
        .isInstanceOf(CampoInvalidoException.class);
    assertThatThrownBy(() ->
            servico.registrar(
                new TransferenciaDados(
                    LocalDate.of(2026, 10, 11),
                    LocalDate.of(2026, 10, 1),
                    contaCorrente.getId(),
                    contaFundo.getId(),
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    "Valor zero",
                    null)))
        .isInstanceOf(CampoInvalidoException.class);
    assertThatThrownBy(() ->
            servico.registrar(
                new TransferenciaDados(
                    LocalDate.of(2026, 10, 11),
                    LocalDate.of(2026, 10, 1),
                    contaCorrente.getId(),
                    contaFundo.getId(),
                    new BigDecimal("100.00"),
                    new BigDecimal("-1.00"),
                    "Tarifa negativa",
                    null)))
        .isInstanceOf(CampoInvalidoException.class);
    assertThatThrownBy(() ->
            servico.registrar(
                new TransferenciaDados(
                    LocalDate.of(2026, 10, 11),
                    LocalDate.of(2026, 10, 1),
                    contaCorrente.getId(),
                    contaFundo.getId(),
                    new BigDecimal("100.00"),
                    BigDecimal.ZERO,
                    "   ",
                    null)))
        .isInstanceOf(CampoInvalidoException.class);
  }
}
