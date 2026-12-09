package br.com.condominio.financeiro.fechamento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.aprovacao.AprovacaoService;
import br.com.condominio.financeiro.armazenamento.ArquivoEnviado;
import br.com.condominio.financeiro.cadastro.alcada.Alcada;
import br.com.condominio.financeiro.cadastro.alcada.AlcadaRepository;
import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.categoria.CategoriaRepository;
import br.com.condominio.financeiro.cadastro.categoria.GrupoCategoria;
import br.com.condominio.financeiro.cadastro.conta.Conta;
import br.com.condominio.financeiro.cadastro.conta.ContaDados;
import br.com.condominio.financeiro.cadastro.conta.ContaRepository;
import br.com.condominio.financeiro.cadastro.conta.TipoConta;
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
import br.com.condominio.financeiro.entrada.Entrada;
import br.com.condominio.financeiro.entrada.EntradaDados;
import br.com.condominio.financeiro.entrada.EntradaService;
import br.com.condominio.financeiro.entrada.FormaRecebimento;
import br.com.condominio.financeiro.entrada.OrigemEntrada;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixo;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixoConfig;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * Testes da FIN-058: estorno de despesa de mês fechado cria despesa negativa ligada ({@code
 * estorno_de}) no mês aberto com aprovação normal; o saldo do mês aberto reflete o estorno e o mês
 * fechado não muda.
 */
@Import(UsuarioAtualFixoConfig.class)
@Transactional
class EstornoDespesaTest extends IntegracaoTest {

  private static final byte[] PDF = "%PDF-1.4\n% fin058\n".getBytes(StandardCharsets.US_ASCII);
  private static final LocalDate SETEMBRO = LocalDate.of(2026, 9, 1);
  private static final LocalDate OUTUBRO = LocalDate.of(2026, 10, 1);

  @Autowired FechamentoRepository fechamentos;
  @Autowired ChecklistFechamentoService checklistService;
  @Autowired DespesaService despesaService;
  @Autowired AprovacaoService aprovacaoService;
  @Autowired EntradaService entradaService;
  @Autowired AlcadaRepository alcadas;
  @Autowired ContaRepository contas;
  @Autowired FornecedorRepository fornecedores;
  @Autowired CategoriaRepository categorias;
  @Autowired UsuarioRepository usuarios;
  @Autowired UsuarioAtualFixo usuarioAtual;
  @Autowired JdbcTemplate jdbc;

  private Usuario lancador;
  private Usuario financeiro;
  private Usuario sindico;
  private Conta conta;
  private Categoria categoria;
  private Fornecedor fornecedor;

  @BeforeEach
  void preparar() {
    jdbc.execute("DELETE FROM fechamento");
    jdbc.execute("DELETE FROM alcada");
    alcadas.save(
        Alcada.nova(
            new BigDecimal("2000.00"),
            new BigDecimal("20000.00"),
            LocalDate.of(2025, 1, 1),
            null,
            null));
    lancador = usuarios.save(Usuario.novo("lanc-058@condominio.com", "Lançador", Perfil.LANCADOR));
    financeiro =
        usuarios.save(Usuario.novo("fin-058@condominio.com", "Financeiro", Perfil.FINANCEIRO));
    sindico = usuarios.save(Usuario.novo("sind-058@condominio.com", "Síndico", Perfil.SINDICO));
    conta =
        contas.save(
            Conta.nova(
                new ContaDados(
                    "Sicoob FIN058",
                    "Sicoob",
                    "4340",
                    "58001-1",
                    TipoConta.CORRENTE,
                    new BigDecimal("10000.00"),
                    LocalDate.of(2025, 1, 1))));
    categoria =
        categorias.save(Categoria.nova("Manutenção FIN058", GrupoCategoria.MANUTENCAO, false));
    fornecedor =
        fornecedores.save(
            Fornecedor.novo(
                new FornecedorDados(
                    "Elevadores FIN058 LTDA",
                    "97458533000153",
                    TipoFornecedor.PJ,
                    categoria.getId(),
                    null,
                    SituacaoFornecedor.ATIVO),
                categoria,
                SituacaoFornecedor.ATIVO));
  }

  @Test
  void estornaDespesaDeMesFechadoComAprovacaoNormalRefletindoNoMesAbertoSemAlterarMesFechado() {
    // 1) Despesa paga em setembro/2026: R$ 2.500,00 líquido + R$ 100,00 ISS = R$ 2.600,00 total.
    usuarioAtual.definir(lancador);
    Despesa original =
        despesaService.lancar(
            new DespesaDados(
                fornecedor.getId(),
                categoria.getId(),
                null,
                "Manutenção mensal elevador",
                SETEMBRO,
                "NF-58-1",
                LocalDate.of(2026, 9, 2),
                1,
                1,
                LocalDate.of(2026, 9, 15),
                null,
                FormaPagamento.BOLETO,
                null,
                OrigemRecurso.PREVISAO_ORCAMENTARIA,
                new BigDecimal("2500.00"),
                new BigDecimal("100.00"),
                BigDecimal.ZERO,
                TipoGasto.FIXO,
                null,
                List.of(
                    new AnexoComprovante(
                        TipoComprovante.NF, new ArquivoEnviado("nf.pdf", PDF), null))));
    usuarioAtual.definir(financeiro);
    aprovacaoService.aprovar(original.getId());
    usuarioAtual.definir(sindico);
    aprovacaoService.aprovar(original.getId());
    usuarioAtual.definir(lancador);
    despesaService.marcarComoPaga(original.getId(), LocalDate.of(2026, 9, 15), conta.getId(), null);

    // Enquanto setembro está aberto, não pode estornar (deve editar/cancelar).
    assertThatThrownBy(() -> despesaService.estornar(original.getId(), OUTUBRO, "Motivo"))
        .isInstanceOf(CampoInvalidoException.class);

    // Entrada em setembro também paga/registrada (R$ 500,00).
    Entrada entradaOriginal =
        entradaService.lancar(
            new EntradaDados(
                LocalDate.of(2026, 9, 10),
                conta.getId(),
                "Morador 202",
                FormaRecebimento.PIX,
                OrigemEntrada.RESERVA_AREA_COMUM,
                "Reserva salão",
                new BigDecimal("500.00"),
                SETEMBRO,
                null));

    // Fecha setembro/2026. Saldo em 30/09 = 10000 + 500 - 2500 = 8000.00.
    fechamentos.save(
        Fechamento.fechar(SETEMBRO, financeiro, OffsetDateTime.now(), "[]", "Fechamento set"));
    assertThat(checklistService.calcularSaldoContaAte(conta, LocalDate.of(2026, 9, 30)))
        .isEqualByComparingTo("8000.00");

    // 2) Validações: motivo obrigatório e destino precisa ser mês aberto.
    assertThatThrownBy(() -> despesaService.estornar(original.getId(), OUTUBRO, "  "))
        .isInstanceOf(CampoInvalidoException.class);
    assertThatThrownBy(() -> despesaService.estornar(original.getId(), SETEMBRO, "Duplicidade"))
        .isInstanceOf(CampoInvalidoException.class);

    // 3) Cria estorno em outubro/2026 -> nasce LANCADA, negativa, ligada por estornoDe.
    Despesa estorno = despesaService.estornar(original.getId(), OUTUBRO, "Cobrança em duplicidade");
    assertThat(estorno.isEstorno()).isTrue();
    assertThat(estorno.getEstornoDe().getId()).isEqualTo(original.getId());
    assertThat(estorno.getCompetencia()).isEqualTo(OUTUBRO);
    assertThat(estorno.getStatus()).isEqualTo(StatusDespesa.LANCADA);
    assertThat(estorno.getValorLiquido()).isEqualByComparingTo("-2500.00");
    assertThat(estorno.getIssRetido()).isEqualByComparingTo("-100.00");
    assertThat(estorno.getValorTotal()).isEqualByComparingTo("-2600.00");
    assertThat(estorno.getDescricao())
        .isEqualTo("ESTORNO DE " + original.getCodigo() + ": Cobrança em duplicidade");

    // Não permite estornar duas vezes a mesma despesa.
    assertThatThrownBy(() -> despesaService.estornar(original.getId(), OUTUBRO, "Outro motivo"))
        .isInstanceOf(CampoInvalidoException.class);

    // 4) Estorno de |2500| > 2000 exige 2 aprovações normais (FINANCEIRO + SINDICO).
    usuarioAtual.definir(financeiro);
    var res1 = aprovacaoService.aprovar(estorno.getId());
    assertThat(res1.totalmenteAprovada()).isFalse();
    assertThat(res1.aprovacoesExigidas()).isEqualTo(2);

    usuarioAtual.definir(sindico);
    var res2 = aprovacaoService.aprovar(estorno.getId());
    assertThat(res2.totalmenteAprovada()).isTrue();

    usuarioAtual.definir(lancador);
    despesaService.marcarComoPaga(estorno.getId(), LocalDate.of(2026, 10, 5), conta.getId(), null);

    // 5) Estorno de entrada em outubro/2026 (-500,00).
    Entrada estornoEntrada =
        entradaService.estornar(
            entradaOriginal.getId(), LocalDate.of(2026, 10, 6), OUTUBRO, "Devolução cancelamento");
    assertThat(estornoEntrada.isEstorno()).isTrue();
    assertThat(estornoEntrada.getValor()).isEqualByComparingTo("-500.00");

    // Mês fechado (setembro) continua exatamente em R$ 8.000,00;
    // Mês aberto (outubro) reflete estorno despesa (+2500) e estorno entrada (-500) = R$ 10.000,00!
    assertThat(checklistService.calcularSaldoContaAte(conta, LocalDate.of(2026, 9, 30)))
        .isEqualByComparingTo("8000.00");
    assertThat(checklistService.calcularSaldoContaAte(conta, LocalDate.of(2026, 10, 31)))
        .isEqualByComparingTo("10000.00");
  }
}
