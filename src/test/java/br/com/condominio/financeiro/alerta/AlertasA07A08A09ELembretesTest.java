package br.com.condominio.financeiro.alerta;

import static br.com.condominio.financeiro.config.RelogioConfig.FUSO;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.condominio.financeiro.RelogioFixoTestConfig;
import br.com.condominio.financeiro.aprovacao.AprovacaoService;
import br.com.condominio.financeiro.armazenamento.ArquivoEnviado;
import br.com.condominio.financeiro.cadastro.alcada.Alcada;
import br.com.condominio.financeiro.cadastro.alcada.AlcadaRepository;
import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.categoria.CategoriaRepository;
import br.com.condominio.financeiro.cadastro.categoria.GrupoCategoria;
import br.com.condominio.financeiro.cadastro.fornecedor.Fornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorDados;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorRepository;
import br.com.condominio.financeiro.cadastro.fornecedor.SituacaoFornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.TipoFornecedor;
import br.com.condominio.financeiro.cadastro.orcamento.Orcamento;
import br.com.condominio.financeiro.cadastro.orcamento.OrcamentoRepository;
import br.com.condominio.financeiro.despesa.AnexoComprovante;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaDados;
import br.com.condominio.financeiro.despesa.DespesaService;
import br.com.condominio.financeiro.despesa.FormaPagamento;
import br.com.condominio.financeiro.despesa.OrigemRecurso;
import br.com.condominio.financeiro.despesa.TipoComprovante;
import br.com.condominio.financeiro.despesa.TipoGasto;
import br.com.condominio.financeiro.fechamento.Fechamento;
import br.com.condominio.financeiro.fechamento.FechamentoRepository;
import br.com.condominio.financeiro.notificacao.JavaMailSenderFalso;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixo;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixoConfig;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Testes da FIN-061: alertas A07 (fundo de reserva), A08 (categoria acima do orçamento no mês), A09
 * (aprovada há mais de 5 dias sem pagamento) e lembrete de fechamento no dia 5 com {@link Clock}
 * fixo.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import({RelogioFixoTestConfig.class, UsuarioAtualFixoConfig.class})
@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class AlertasA07A08A09ELembretesTest {

  @Container @ServiceConnection
  static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer(DockerImageName.parse("postgres:16.16"));

  private static final byte[] PDF = "%PDF-1.4\n% fin061\n".getBytes(StandardCharsets.US_ASCII);

  @Autowired DespesaService despesaService;
  @Autowired AprovacaoService aprovacaoService;
  @Autowired AlertaRepository alertas;
  @Autowired RotinaAlertasELembretesService rotina;
  @Autowired JavaMailSenderFalso mailSender;
  @Autowired OrcamentoRepository orcamentos;
  @Autowired FechamentoRepository fechamentos;
  @Autowired AlcadaRepository alcadas;
  @Autowired FornecedorRepository fornecedores;
  @Autowired CategoriaRepository categorias;
  @Autowired UsuarioRepository usuarios;
  @Autowired UsuarioAtualFixo usuarioAtual;

  @Test
  void testaA07A08A09ELembreteFechamentoDia5ComClockFixo() {
    alcadas.save(
        Alcada.nova(
            new BigDecimal("2000.00"),
            new BigDecimal("20000.00"),
            LocalDate.of(2025, 1, 1),
            null,
            null));
    Usuario lancador =
        usuarios.save(Usuario.novo("lanc-061@condominio.com", "Ana Lançadora", Perfil.LANCADOR));
    Usuario financeiro =
        usuarios.save(
            Usuario.novo("fin-061@condominio.com", "Carlos Financeiro", Perfil.FINANCEIRO));

    Categoria catManutencao =
        categorias.save(Categoria.nova("Manutenção FIN061", GrupoCategoria.MANUTENCAO, true));
    Fornecedor forn =
        fornecedores.save(
            Fornecedor.novo(
                new FornecedorDados(
                    "Fornecedor FIN061 LTDA",
                    "97458533000153",
                    TipoFornecedor.PJ,
                    catManutencao.getId(),
                    null,
                    SituacaoFornecedor.ATIVO),
                catManutencao,
                SituacaoFornecedor.ATIVO));

    // Orçamento de R$ 1.000,00 para outubro/2026 nesta categoria.
    orcamentos.save(Orcamento.novo(2026, catManutencao, 10, new BigDecimal("1000.00")));

    // 1) A07: despesa com FUNDO_RESERVA gera alerta A07; valor 700 <= 1000 -> sem A08 ainda.
    usuarioAtual.definir(lancador);
    Despesa dFundo =
        lancar(
            forn, catManutencao, "NF-61-1", new BigDecimal("700.00"), OrigemRecurso.FUNDO_RESERVA);
    assertThat(alertas.findDetalhadosPorDespesa(dFundo.getId()))
        .extracting(Alerta::getRegra)
        .contains("A07")
        .doesNotContain("A08");

    // 2) A08: segunda despesa de R$ 450,00 na mesma categoria/mês (total 1.150 > 1.000) -> gera
    // A08.
    Despesa dEstouro =
        lancar(
            forn,
            catManutencao,
            "NF-61-2",
            new BigDecimal("450.00"),
            OrigemRecurso.PREVISAO_ORCAMENTARIA);
    assertThat(alertas.findDetalhadosPorDespesa(dEstouro.getId()))
        .extracting(Alerta::getRegra)
        .contains("A08")
        .doesNotContain("A07");

    // 3) A09 com Clock fixo: aprova dEstouro em 2026-11-16 (RelogioFixoTestConfig).
    usuarioAtual.definir(financeiro);
    aprovacaoService.aprovar(dEstouro.getId());

    // 4 dias depois (2026-11-20 08:00 BRT) -> ainda dentro do prazo (0 alertas).
    mailSender.limpar();
    Clock clock4Dias = Clock.fixed(Instant.parse("2026-11-20T11:00:00Z"), FUSO);
    assertThat(rotina.verificarDespesasAprovadasSemPagamento(clock4Dias)).isZero();
    assertThat(mailSender.enviados()).isEmpty();

    // 6 dias depois (2026-11-22 08:00 BRT) -> dispara A09 e envia e-mail ao lançador.
    Clock clock6Dias = Clock.fixed(Instant.parse("2026-11-22T11:00:00Z"), FUSO);
    assertThat(rotina.verificarDespesasAprovadasSemPagamento(clock6Dias)).isEqualTo(1);
    assertThat(alertas.findDetalhadosPorDespesa(dEstouro.getId()))
        .extracting(Alerta::getRegra)
        .contains("A09");
    assertThat(mailSender.enviados())
        .hasSize(1)
        .allSatisfy(m -> {
          assertThat(m.getTo()).containsExactly(lancador.getEmail());
          assertThat(m.getSubject()).contains(dEstouro.getCodigo());
        });

    // Segunda execução no mesmo dia não duplica alerta nem e-mail.
    mailSender.limpar();
    assertThat(rotina.verificarDespesasAprovadasSemPagamento(clock6Dias)).isZero();
    assertThat(mailSender.enviados()).isEmpty();

    // 4) Lembrete de fechamento no dia 5 com Clock fixo.
    // Dia 4 -> não envia.
    mailSender.limpar();
    Clock dia4 = Clock.fixed(Instant.parse("2026-11-04T11:00:00Z"), FUSO);
    assertThat(rotina.enviarLembreteFechamento(dia4)).isFalse();
    assertThat(mailSender.enviados()).isEmpty();

    // Dia 5 (outubro/2026 ainda aberto) -> envia lembrete ao FINANCEIRO.
    Clock dia5 = Clock.fixed(Instant.parse("2026-11-05T11:00:00Z"), FUSO);
    assertThat(rotina.enviarLembreteFechamento(dia5)).isTrue();
    assertThat(mailSender.enviados())
        .hasSize(1)
        .allSatisfy(m -> {
          assertThat(m.getTo()).contains(financeiro.getEmail());
          assertThat(m.getSubject()).contains("10/2026");
        });

    // Fecha outubro/2026 -> dia 5 não envia mais lembrete.
    fechamentos.save(
        Fechamento.fechar(
            LocalDate.of(2026, 10, 1), financeiro, OffsetDateTime.now(dia5), "[]", null));
    mailSender.limpar();
    assertThat(rotina.enviarLembreteFechamento(dia5)).isFalse();
    assertThat(mailSender.enviados()).isEmpty();
  }

  private Despesa lancar(
      Fornecedor forn, Categoria cat, String nf, BigDecimal valor, OrigemRecurso origem) {
    return despesaService.lancar(
        new DespesaDados(
            forn.getId(),
            cat.getId(),
            null,
            "Serviço " + nf,
            LocalDate.of(2026, 10, 1),
            nf,
            LocalDate.of(2026, 10, 2),
            1,
            1,
            LocalDate.of(2026, 10, 15),
            null,
            FormaPagamento.BOLETO,
            null,
            origem,
            valor,
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            TipoGasto.EVENTUAL,
            null,
            List.of(
                new AnexoComprovante(
                    TipoComprovante.NF, new ArquivoEnviado("nf.pdf", PDF), null))));
  }
}
