package br.com.condominio.financeiro.despesa.regras;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.categoria.CategoriaRepository;
import br.com.condominio.financeiro.cadastro.categoria.GrupoCategoria;
import br.com.condominio.financeiro.cadastro.conta.Conta;
import br.com.condominio.financeiro.cadastro.conta.ContaDados;
import br.com.condominio.financeiro.cadastro.conta.ContaRepository;
import br.com.condominio.financeiro.cadastro.conta.TipoConta;
import br.com.condominio.financeiro.cadastro.contrato.Contrato;
import br.com.condominio.financeiro.cadastro.contrato.ContratoDados;
import br.com.condominio.financeiro.cadastro.contrato.ContratoRepository;
import br.com.condominio.financeiro.cadastro.contrato.SituacaoContrato;
import br.com.condominio.financeiro.cadastro.fornecedor.Fornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorDados;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorRepository;
import br.com.condominio.financeiro.cadastro.fornecedor.SituacaoFornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.TipoFornecedor;
import br.com.condominio.financeiro.despesa.AnexoComprovante;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaDados;
import br.com.condominio.financeiro.despesa.DespesaRepository;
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
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * Testes das regras B08 (comprovante NF/BOLETO obrigatório), B10 (campos travados após aprovação) e
 * B11 (justificativa quando valor difere mais de 1% do contrato) — FIN-029.
 */
@Import(UsuarioAtualFixoConfig.class)
@Transactional
class RegrasB08B10B11Test extends IntegracaoTest {

  @Autowired DespesaService servico;
  @Autowired DespesaRepository despesas;
  @Autowired RegraB08ComprovanteObrigatorio b08;
  @Autowired RegraB10CamposTravadosAposAprovacao b10;
  @Autowired RegraB11JustificativaDiferencaContrato b11;
  @Autowired FornecedorRepository fornecedores;
  @Autowired CategoriaRepository categorias;
  @Autowired ContratoRepository contratos;
  @Autowired ContaRepository contas;
  @Autowired UsuarioRepository usuarios;
  @Autowired UsuarioAtualFixo usuarioAtual;
  @Autowired JdbcTemplate jdbc;

  @PersistenceContext EntityManager em;

  private Fornecedor fornecedor;
  private Categoria categoria;
  private Contrato contratoComValor;
  private Contrato contratoSemValor;
  private Conta conta;

  @BeforeEach
  void prepararBase() {
    Usuario lancador =
        usuarios.save(Usuario.novo("lanc-b08@condominio.com", "Lançador B08", Perfil.LANCADOR));
    usuarioAtual.definir(lancador);
    categoria = categorias.save(Categoria.nova("Segurança B08", GrupoCategoria.ORDINARIA, false));
    fornecedor =
        fornecedores.save(
            Fornecedor.novo(
                new FornecedorDados(
                    "New Line B08",
                    "97458533000153",
                    TipoFornecedor.PJ,
                    categoria.getId(),
                    null,
                    SituacaoFornecedor.ATIVO),
                categoria,
                SituacaoFornecedor.ATIVO));
    contratoComValor =
        contratos.save(
            Contrato.novo(
                new ContratoDados(
                    fornecedor.getId(),
                    categoria.getId(),
                    "Monitoramento mensal B08",
                    new BigDecimal("6500.00"),
                    null,
                    LocalDate.of(2025, 1, 1),
                    null,
                    null,
                    null,
                    false,
                    SituacaoContrato.VIGENTE,
                    null),
                fornecedor,
                categoria));
    contratoSemValor =
        contratos.save(
            Contrato.novo(
                new ContratoDados(
                    fornecedor.getId(),
                    categoria.getId(),
                    "Obra variável B08",
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    true,
                    SituacaoContrato.VIGENTE,
                    null),
                fornecedor,
                categoria));
    conta =
        contas.save(
            Conta.nova(
                new ContaDados(
                    "Sicoob B08",
                    "Sicoob",
                    null,
                    null,
                    TipoConta.CORRENTE,
                    BigDecimal.ZERO,
                    LocalDate.of(2025, 11, 1))));
  }

  private DespesaDados dados(
      Contrato contrato,
      BigDecimal valorLiquido,
      String justificativa,
      LocalDate dataPagamento,
      Long contaId,
      List<AnexoComprovante> anexos) {
    return new DespesaDados(
        fornecedor.getId(),
        categoria.getId(),
        contrato == null ? null : contrato.getId(),
        "Serviço mensal B08",
        LocalDate.of(2026, 10, 1),
        "NF-" + valorLiquido.toPlainString(),
        LocalDate.of(2026, 10, 5),
        1,
        1,
        LocalDate.of(2026, 10, 20),
        dataPagamento,
        FormaPagamento.BOLETO,
        contaId,
        OrigemRecurso.PREVISAO_ORCAMENTARIA,
        valorLiquido,
        BigDecimal.ZERO,
        BigDecimal.ZERO,
        TipoGasto.FIXO,
        justificativa,
        anexos);
  }

  private static List<AnexoComprovante> comNf() {
    return List.of(
        AnexoComprovante.deUrlExterna(
            TipoComprovante.NF, "https://drive.google.com/open?id=nf-b08"));
  }

  @Test
  void b08_exigeNfOuBoletoParaLancadaMasLiberaRascunhoETarifaDoExtrato() {
    // Sem comprovante: bloqueada ao lançar.
    assertThatThrownBy(() ->
            servico.lancar(dados(null, new BigDecimal("500.00"), null, null, null, List.of())))
        .isInstanceOfSatisfying(
            ValidacaoDespesaException.class,
            ex -> {
              assertThat(ex.getViolacoes()).extracting(ViolacaoRegra::regra).containsExactly("B08");
              assertThat(ex.mensagensPorCampo()).containsKey("comprovantes");
            });

    // Apenas comprovante OUTRO (nem NF nem BOLETO): também bloqueada.
    List<AnexoComprovante> soOutro =
        List.of(
            AnexoComprovante.deUrlExterna(
                TipoComprovante.OUTRO, "https://drive.google.com/open?id=outro"));
    assertThatThrownBy(
            () -> servico.lancar(dados(null, new BigDecimal("500.00"), null, null, null, soOutro)))
        .isInstanceOf(ValidacaoDespesaException.class);

    // Rascunho sem comprovante passa.
    Despesa rascunho =
        servico.salvarRascunho(dados(null, new BigDecimal("500.00"), null, null, null, List.of()));
    assertThat(rascunho.getStatus()).isEqualTo(StatusDespesa.RASCUNHO);

    // Com BOLETO passa.
    List<AnexoComprovante> comBoleto =
        List.of(
            AnexoComprovante.deUrlExterna(
                TipoComprovante.BOLETO, "https://drive.google.com/open?id=boleto"));
    assertThat(
            servico
                .lancar(dados(null, new BigDecimal("501.00"), null, null, null, comBoleto))
                .getId())
        .isNotNull();

    // Exceção: tarifa bancária gerada a partir do extrato conciliado passa sem NF/BOLETO.
    ContextoDespesa tarifaExtrato =
        new ContextoDespesa(
            null,
            null,
            StatusDespesa.LANCADA,
            LocalDate.of(2026, 11, 16),
            fornecedor,
            categoria,
            null,
            conta,
            "Tarifa bancária Sicoob",
            LocalDate.of(2026, 10, 1),
            null,
            null,
            1,
            1,
            null,
            LocalDate.of(2026, 10, 15),
            FormaPagamento.DEBITO_AUTOMATICO,
            OrigemRecurso.SALDO_EM_CONTA,
            new BigDecimal("12.50"),
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            new BigDecimal("12.50"),
            TipoGasto.EVENTUAL,
            null,
            List.of(),
            true);
    assertThat(b08.codigo()).isEqualTo("B08");
    assertThat(b08.avaliar(tarifaExtrato)).isEmpty();
  }

  @Test
  void b10_bloqueiaEditarValorAposAprovadaMasPermiteAtualizarPagamentoContaEComprovante() {
    Despesa despesa =
        servico.lancar(
            dados(contratoComValor, new BigDecimal("6500.00"), null, null, null, comNf()));
    despesas.flush();

    // Antes de aprovar (LANCADA), editar o valor é permitido.
    servico.alterar(
        despesa.getId(),
        dados(contratoComValor, new BigDecimal("6520.00"), null, null, null, List.of()));
    despesas.flush();
    assertThat(servico.buscar(despesa.getId()).getValorLiquido()).isEqualByComparingTo("6520.00");

    // Simula despesa já APROVADA (a aprovação formal entra na fase 3).
    jdbc.update("UPDATE despesa SET status = 'APROVADA' WHERE id = ?", despesa.getId());
    em.clear();

    // Tentativa de alterar o valor depois de aprovada é bloqueada pela B10.
    assertThatThrownBy(() ->
            servico.alterar(
                despesa.getId(),
                dados(
                    contratoComValor,
                    new BigDecimal("6530.00"),
                    null,
                    LocalDate.of(2026, 10, 20),
                    conta.getId(),
                    List.of())))
        .isInstanceOfSatisfying(
            ValidacaoDespesaException.class,
            ex -> {
              assertThat(ex.getViolacoes()).extracting(ViolacaoRegra::regra).contains("B10");
              assertThat(ex.mensagensPorCampo()).containsKeys("valorLiquido", "valorTotal");
            });

    // Atualizar apenas data_pagamento, conta e anexar comprovante de pagamento passa.
    List<AnexoComprovante> comprovantePagamento =
        List.of(
            AnexoComprovante.deUrlExterna(
                TipoComprovante.COMPROVANTE_PAGAMENTO,
                "https://drive.google.com/open?id=comprovante-pgto"));
    Despesa atualizada =
        servico.alterar(
            despesa.getId(),
            dados(
                contratoComValor,
                new BigDecimal("6520.00"),
                null,
                LocalDate.of(2026, 10, 20),
                conta.getId(),
                comprovantePagamento));

    assertThat(b10.codigo()).isEqualTo("B10");
    assertThat(atualizada.getDataPagamento()).isEqualTo(LocalDate.of(2026, 10, 20));
    assertThat(atualizada.getConta().getId()).isEqualTo(conta.getId());
    assertThat(servico.listarComprovantes(despesa.getId()))
        .extracting(c -> c.getTipo())
        .containsExactly(TipoComprovante.NF, TipoComprovante.COMPROVANTE_PAGAMENTO);
  }

  @Test
  void b11_exigeJustificativaQuandoValorDifereMaisDeUmPorCentoDoContrato() {
    assertThat(b11.codigo()).isEqualTo("B11");

    // Exatamente +1% (6565,00) e -1% (6435,00) passam sem justificativa.
    assertThat(
            servico
                .lancar(
                    dados(contratoComValor, new BigDecimal("6565.00"), null, null, null, comNf()))
                .getId())
        .isNotNull();
    assertThat(
            servico
                .lancar(
                    dados(contratoComValor, new BigDecimal("6435.00"), null, null, null, comNf()))
                .getId())
        .isNotNull();

    // Acima de +1% (6565,01) sem justificativa: bloqueada pela B11.
    assertThatThrownBy(() ->
            servico.lancar(
                dados(contratoComValor, new BigDecimal("6565.01"), null, null, null, comNf())))
        .isInstanceOfSatisfying(
            ValidacaoDespesaException.class,
            ex -> {
              assertThat(ex.getViolacoes()).extracting(ViolacaoRegra::regra).containsExactly("B11");
              assertThat(ex.mensagensPorCampo()).containsKey("justificativaValor");
            });

    // Abaixo de -1% (6434,99) sem justificativa: bloqueada pela B11.
    assertThatThrownBy(() ->
            servico.lancar(
                dados(contratoComValor, new BigDecimal("6434.99"), "   ", null, null, comNf())))
        .isInstanceOf(ValidacaoDespesaException.class);

    // Acima de +1% COM justificativa: passa.
    Despesa comJustificativa =
        servico.lancar(
            dados(
                contratoComValor,
                new BigDecimal("7300.00"),
                "Horas extras aprovadas pelo síndico",
                null,
                null,
                comNf()));
    assertThat(comJustificativa.getJustificativaValor())
        .isEqualTo("Horas extras aprovadas pelo síndico");

    // Contrato sem valor mensal de referência (ex.: obra em partes): passa sem justificativa.
    assertThat(
            servico
                .lancar(
                    dados(contratoSemValor, new BigDecimal("22818.20"), null, null, null, comNf()))
                .getId())
        .isNotNull();
  }
}
