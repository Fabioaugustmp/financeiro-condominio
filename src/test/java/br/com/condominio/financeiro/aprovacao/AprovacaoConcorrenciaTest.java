package br.com.condominio.financeiro.aprovacao;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.condominio.financeiro.RelogioFixoTestConfig;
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
import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.despesa.AnexoComprovante;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaDados;
import br.com.condominio.financeiro.despesa.DespesaService;
import br.com.condominio.financeiro.despesa.FormaPagamento;
import br.com.condominio.financeiro.despesa.OrigemRecurso;
import br.com.condominio.financeiro.despesa.StatusDespesa;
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
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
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
 * Teste de concorrência real da FIN-040: duas threads aprovam a mesma despesa ao mesmo tempo sobre
 * PostgreSQL dedicado, validando que o bloqueio pessimista ({@code PESSIMISTIC_WRITE}) sempre leva
 * a estado consistente sem aprovações duplicadas.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import({RelogioFixoTestConfig.class, UsuarioAtualFixoConfig.class})
@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class AprovacaoConcorrenciaTest {

  @Container @ServiceConnection
  static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer(DockerImageName.parse("postgres:16.16"));

  private static final byte[] PDF = "%PDF-1.4\n% conc\n".getBytes(StandardCharsets.US_ASCII);

  @Autowired AprovacaoService servico;
  @Autowired AprovacaoRepository aprovacoes;
  @Autowired DespesaService despesaService;
  @Autowired AlcadaRepository alcadas;
  @Autowired FornecedorRepository fornecedores;
  @Autowired CategoriaRepository categorias;
  @Autowired UsuarioRepository usuarios;
  @Autowired UsuarioAtualFixo usuarioAtual;

  @Test
  void duasThreadsAprovandoAoMesmoTempoResultamEmEstadoConsistente() throws Exception {
    alcadas.save(
        Alcada.nova(
            new BigDecimal("2000.00"),
            new BigDecimal("20000.00"),
            LocalDate.of(2025, 1, 1),
            null,
            null));

    Usuario lancador =
        usuarios.save(Usuario.novo("lanc-conc@condominio.com", "Lançador", Perfil.LANCADOR));
    Usuario fin1 =
        usuarios.save(Usuario.novo("fin1-conc@condominio.com", "Financeiro 1", Perfil.FINANCEIRO));
    Usuario fin2 =
        usuarios.save(Usuario.novo("fin2-conc@condominio.com", "Financeiro 2", Perfil.FINANCEIRO));
    Usuario sindico =
        usuarios.save(Usuario.novo("sind-conc@condominio.com", "Síndico", Perfil.SINDICO));

    Categoria cat =
        categorias.save(Categoria.nova("Categoria Concorrência", GrupoCategoria.MANUTENCAO, false));
    Fornecedor forn =
        fornecedores.save(
            Fornecedor.novo(
                new FornecedorDados(
                    "Fornecedor Concorrência LTDA",
                    "97458533000153",
                    TipoFornecedor.PJ,
                    cat.getId(),
                    null,
                    SituacaoFornecedor.ATIVO),
                cat,
                SituacaoFornecedor.ATIVO));

    // Cenário 1: despesa de 1 aprovação (R$ 1.000) com 2 FINANCEIROs aprovando ao mesmo tempo ->
    // exatamente 1 vence e a outra recebe CampoInvalidoException.
    Despesa umaAprovacao = lancar(lancador, forn, cat, "NF-CONC-1", new BigDecimal("1000.00"));
    List<Object> res1 = executarConcorrente(umaAprovacao.getId(), fin1, fin2);
    long sucessos1 = res1.stream().filter(ResultadoAprovacao.class::isInstance).count();
    long bloqueios1 = res1.stream().filter(CampoInvalidoException.class::isInstance).count();
    assertThat(sucessos1).isEqualTo(1);
    assertThat(bloqueios1).isEqualTo(1);

    usuarioAtual.definir(fin1);
    assertThat(despesaService.buscar(umaAprovacao.getId()).getStatus())
        .isEqualTo(StatusDespesa.APROVADA);
    assertThat(aprovacoes.findDetalhadasPorDespesa(umaAprovacao.getId())).hasSize(1);

    // Cenário 2: despesa de 2 aprovações (R$ 5.000) com FINANCEIRO e SÍNDICO aprovando ao mesmo
    // tempo -> ambas concluem em ordem serializada pelo PESSIMISTIC_WRITE e status vira APROVADA.
    Despesa duasAprovacoes = lancar(lancador, forn, cat, "NF-CONC-2", new BigDecimal("5000.00"));
    List<Object> res2 = executarConcorrente(duasAprovacoes.getId(), fin1, sindico);
    assertThat(res2).allMatch(ResultadoAprovacao.class::isInstance);

    usuarioAtual.definir(fin1);
    assertThat(despesaService.buscar(duasAprovacoes.getId()).getStatus())
        .isEqualTo(StatusDespesa.APROVADA);
    assertThat(aprovacoes.findDetalhadasPorDespesa(duasAprovacoes.getId())).hasSize(2);
  }

  private List<Object> executarConcorrente(Long despesaId, Usuario u1, Usuario u2)
      throws Exception {
    CountDownLatch prontas = new CountDownLatch(2);
    CountDownLatch largada = new CountDownLatch(1);
    try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
      Callable<Object> tarefa1 = tarefaAprovar(despesaId, u1, prontas, largada);
      Callable<Object> tarefa2 = tarefaAprovar(despesaId, u2, prontas, largada);
      Future<Object> f1 = pool.submit(tarefa1);
      Future<Object> f2 = pool.submit(tarefa2);
      assertThat(prontas.await(5, TimeUnit.SECONDS)).isTrue();
      largada.countDown();
      return List.of(f1.get(15, TimeUnit.SECONDS), f2.get(15, TimeUnit.SECONDS));
    }
  }

  private Callable<Object> tarefaAprovar(
      Long despesaId, Usuario aprovador, CountDownLatch prontas, CountDownLatch largada) {
    return () -> {
      usuarioAtual.definirNaThread(aprovador);
      try {
        prontas.countDown();
        largada.await(5, TimeUnit.SECONDS);
        return servico.aprovar(despesaId);
      } catch (Exception e) {
        return e;
      } finally {
        usuarioAtual.limparNaThread();
      }
    };
  }

  private Despesa lancar(
      Usuario lancador, Fornecedor forn, Categoria cat, String nf, BigDecimal valor) {
    usuarioAtual.definir(lancador);
    return despesaService.lancar(
        new DespesaDados(
            forn.getId(),
            cat.getId(),
            null,
            "Serviço concorrência " + nf,
            LocalDate.of(2026, 10, 1),
            nf,
            LocalDate.of(2026, 10, 2),
            1,
            1,
            LocalDate.of(2026, 10, 15),
            null,
            FormaPagamento.PIX,
            null,
            OrigemRecurso.PREVISAO_ORCAMENTARIA,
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
