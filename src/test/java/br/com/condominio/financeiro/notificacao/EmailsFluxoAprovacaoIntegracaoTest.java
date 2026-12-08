package br.com.condominio.financeiro.notificacao;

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
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Testes da FIN-045: destinatários e assuntos dos e-mails automáticos enviados após o commit em
 * cada etapa do fluxo de lançamento e aprovação de despesas.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import({RelogioFixoTestConfig.class, UsuarioAtualFixoConfig.class})
@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class EmailsFluxoAprovacaoIntegracaoTest {

  @Container @ServiceConnection
  static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer(DockerImageName.parse("postgres:16.16"));

  private static final byte[] PDF = "%PDF-1.4\n% fin045\n".getBytes(StandardCharsets.US_ASCII);

  @Autowired DespesaService despesaService;
  @Autowired AprovacaoService aprovacaoService;
  @Autowired JavaMailSenderFalso mailSender;
  @Autowired AlcadaRepository alcadas;
  @Autowired FornecedorRepository fornecedores;
  @Autowired CategoriaRepository categorias;
  @Autowired UsuarioRepository usuarios;
  @Autowired UsuarioAtualFixo usuarioAtual;

  @Test
  void enviaEmailsCorretosParaLancamentoFundoDeReservaPrimeiraAprovacaoAprovadaERecusada() {
    alcadas.save(
        Alcada.nova(
            new BigDecimal("2000.00"),
            new BigDecimal("20000.00"),
            LocalDate.of(2025, 1, 1),
            null,
            null));

    Usuario lancador =
        usuarios.save(Usuario.novo("lanc-045@condominio.com", "Ana Lançadora", Perfil.LANCADOR));
    Usuario financeiro =
        usuarios.save(
            Usuario.novo("fin-045@condominio.com", "Carlos Financeiro", Perfil.FINANCEIRO));
    Usuario sindico =
        usuarios.save(Usuario.novo("sind-045@condominio.com", "João Síndico", Perfil.SINDICO));
    Usuario revisor =
        usuarios.save(Usuario.novo("rev-045@condominio.com", "Clara Revisora", Perfil.REVISOR));

    Categoria catReserva =
        categorias.save(Categoria.nova("Obras FIN045", GrupoCategoria.OBRA, true));
    Fornecedor forn =
        fornecedores.save(
            Fornecedor.novo(
                new FornecedorDados(
                    "Construtora FIN045 LTDA",
                    "97458533000153",
                    TipoFornecedor.PJ,
                    catReserva.getId(),
                    null,
                    SituacaoFornecedor.ATIVO),
                catReserva,
                SituacaoFornecedor.ATIVO));

    // 1) Despesa lançada normal (R$ 4.000 -> exige 2 aprovações) -> e-mail só para FINANCEIRO.
    mailSender.limpar();
    usuarioAtual.definir(lancador);
    Despesa d1 =
        lancar(
            forn,
            catReserva,
            "NF-045-1",
            new BigDecimal("4000.00"),
            OrigemRecurso.PREVISAO_ORCAMENTARIA);

    assertThat(mailSender.enviados()).hasSize(1);
    SimpleMailMessage emailLancada = mailSender.enviados().get(0);
    assertThat(emailLancada.getTo()).containsExactly(financeiro.getEmail());
    assertThat(emailLancada.getSubject())
        .contains("Nova despesa para aprovação")
        .contains(d1.getCodigo());

    // 2) 1ª de 2 aprovações (FINANCEIRO aprova d1) -> e-mail para SÍNDICO.
    mailSender.limpar();
    usuarioAtual.definir(financeiro);
    aprovacaoService.aprovar(d1.getId());

    assertThat(mailSender.enviados()).hasSize(1);
    SimpleMailMessage emailSegunda = mailSender.enviados().get(0);
    assertThat(emailSegunda.getTo()).containsExactly(sindico.getEmail());
    assertThat(emailSegunda.getSubject())
        .contains("Aguardando 2ª aprovação")
        .contains(d1.getCodigo());

    // 3) 2ª aprovação (SÍNDICO aprova d1) -> e-mail de aprovada para quem lançou.
    mailSender.limpar();
    usuarioAtual.definir(sindico);
    aprovacaoService.aprovar(d1.getId());

    assertThat(mailSender.enviados()).hasSize(1);
    SimpleMailMessage emailAprovada = mailSender.enviados().get(0);
    assertThat(emailAprovada.getTo()).containsExactly(lancador.getEmail());
    assertThat(emailAprovada.getSubject()).contains("Despesa aprovada").contains(d1.getCodigo());

    // 4) Despesa lançada com FUNDO_RESERVA -> e-mail para FINANCEIRO + aviso para SÍNDICO e
    // REVISOR.
    mailSender.limpar();
    usuarioAtual.definir(lancador);
    Despesa dFundo =
        lancar(
            forn, catReserva, "NF-045-2", new BigDecimal("1500.00"), OrigemRecurso.FUNDO_RESERVA);

    assertThat(mailSender.enviados()).hasSize(2);
    assertThat(mailSender.enviados())
        .anySatisfy(m -> {
          assertThat(m.getTo()).containsExactly(financeiro.getEmail());
          assertThat(m.getSubject()).contains("Nova despesa para aprovação");
        })
        .anySatisfy(m -> {
          assertThat(m.getTo()).containsExactlyInAnyOrder(sindico.getEmail(), revisor.getEmail());
          assertThat(m.getSubject()).contains("Fundo de Reserva").contains(dFundo.getCodigo());
        });

    // 5) Recusa -> e-mail para quem lançou com assunto de recusa e motivo no corpo.
    mailSender.limpar();
    usuarioAtual.definir(financeiro);
    aprovacaoService.recusar(dFundo.getId(), "Falta orçamento comparativo.");

    assertThat(mailSender.enviados()).hasSize(1);
    SimpleMailMessage emailRecusada = mailSender.enviados().get(0);
    assertThat(emailRecusada.getTo()).containsExactly(lancador.getEmail());
    assertThat(emailRecusada.getSubject())
        .contains("Despesa recusada")
        .contains(dFundo.getCodigo());
    assertThat(emailRecusada.getText()).contains("Falta orçamento comparativo.");
  }

  private Despesa lancar(
      Fornecedor forn, Categoria cat, String nf, BigDecimal valor, OrigemRecurso origem) {
    return despesaService.lancar(
        new DespesaDados(
            forn.getId(),
            cat.getId(),
            null,
            "Serviço e-mail " + nf,
            LocalDate.of(2026, 10, 1),
            nf,
            LocalDate.of(2026, 10, 2),
            1,
            1,
            LocalDate.of(2026, 10, 15),
            null,
            FormaPagamento.PIX,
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
