package br.com.condominio.financeiro.despesa.regras;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.categoria.CategoriaRepository;
import br.com.condominio.financeiro.cadastro.categoria.GrupoCategoria;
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
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

/**
 * Testes da FIN-027 (B06: série de parcelas do contrato), reproduzindo os achados D0037, D0038,
 * D0364, D0365 ("01/01" num contrato de 36), D0315 ("18/46" num contrato de 48) e D0343/D0366 (obra
 * em 2 partes na mesma competência).
 */
@Import(UsuarioAtualFixoConfig.class)
@Transactional
class RegraB06SerieParcelasContratoTest extends IntegracaoTest {

  @Autowired DespesaService servico;
  @Autowired DespesaRepository despesas;
  @Autowired RegraB06SerieParcelasContrato b06;
  @Autowired ContratoRepository contratos;
  @Autowired FornecedorRepository fornecedores;
  @Autowired CategoriaRepository categorias;
  @Autowired UsuarioRepository usuarios;
  @Autowired UsuarioAtualFixo usuarioAtual;

  private Fornecedor fornecedor;
  private Categoria categoria;
  private Contrato contratoMonitoramento36;
  private Contrato contratoObra48EmPartes;
  private Contrato contratoContinuoSemTotal;

  @BeforeEach
  void prepararBase() {
    Usuario lancador =
        usuarios.save(Usuario.novo("lanc-b06@condominio.com", "Lançador B06", Perfil.LANCADOR));
    usuarioAtual.definir(lancador);
    categoria = categorias.save(Categoria.nova("Segurança B06", GrupoCategoria.ORDINARIA, false));
    fornecedor =
        fornecedores.save(
            Fornecedor.novo(
                new FornecedorDados(
                    "New Line B06",
                    "97458533000153",
                    TipoFornecedor.PJ,
                    categoria.getId(),
                    null,
                    SituacaoFornecedor.ATIVO),
                categoria,
                SituacaoFornecedor.ATIVO));
    contratoMonitoramento36 =
        contratos.save(
            Contrato.novo(
                new ContratoDados(
                    fornecedor.getId(),
                    categoria.getId(),
                    "Serviço de segurança e monitoramento B06",
                    new BigDecimal("6500.00"),
                    36,
                    LocalDate.of(2024, 12, 1),
                    null,
                    null,
                    null,
                    false,
                    SituacaoContrato.VIGENTE,
                    null),
                fornecedor,
                categoria));
    contratoObra48EmPartes =
        contratos.save(
            Contrato.novo(
                new ContratoDados(
                    fornecedor.getId(),
                    categoria.getId(),
                    "Financiamento cobertura garagem B06 (2 partes)",
                    null,
                    48,
                    LocalDate.of(2024, 12, 1),
                    null,
                    null,
                    null,
                    true,
                    SituacaoContrato.VIGENTE,
                    null),
                fornecedor,
                categoria));
    contratoContinuoSemTotal =
        contratos.save(
            Contrato.novo(
                new ContratoDados(
                    fornecedor.getId(),
                    categoria.getId(),
                    "Mão de obra mensal contínua B06",
                    new BigDecimal("73211.08"),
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
  }

  private DespesaDados dados(
      Contrato contrato,
      String nf,
      int parcela,
      int totalParcelas,
      LocalDate competencia,
      BigDecimal valor) {
    return new DespesaDados(
        fornecedor.getId(),
        categoria.getId(),
        contrato == null ? null : contrato.getId(),
        "Parcela contrato B06",
        competencia,
        nf,
        competencia.plusDays(5),
        parcela,
        totalParcelas,
        competencia.plusDays(15),
        null,
        FormaPagamento.BOLETO,
        null,
        OrigemRecurso.PREVISAO_ORCAMENTARIA,
        valor,
        BigDecimal.ZERO,
        BigDecimal.ZERO,
        TipoGasto.FIXO,
        "Valor conferido no teste B06",
        List.of(
            AnexoComprovante.deUrlExterna(
                TipoComprovante.NF, "https://drive.google.com/open?id=b06-nf")));
  }

  @ParameterizedTest(name = "B06 bloqueia {0} lançado como 01/01 em contrato de 36 parcelas")
  @CsvSource({
    "D0037, 2025-10-01, 6067.75",
    "D0038, 2025-11-01, 19530.00",
    "D0364, 2026-05-01, 6067.75",
    "D0365, 2026-06-01, 19530.00"
  })
  void b06_D0037_D0038_D0364_D0365_bloqueia01De01EmContratoDe36Parcelas(
      String idAchado, LocalDate competencia, BigDecimal valor) {
    assertThatThrownBy(() ->
            servico.lancar(
                dados(contratoMonitoramento36, "NF-" + idAchado, 1, 1, competencia, valor)))
        .as("Achado %s", idAchado)
        .isInstanceOfSatisfying(
            ValidacaoDespesaException.class,
            ex -> {
              assertThat(ex.getViolacoes()).extracting(ViolacaoRegra::regra).contains("B06");
              assertThat(ex.mensagensPorCampo()).containsKey("totalParcelas");
              assertThat(ex.mensagensPorCampo().get("totalParcelas").get(0)).contains("36");
            });
  }

  @Test
  void b06_D0315_bloqueiaTotalDe46ParcelasEmContratoDe48() {
    assertThatThrownBy(() ->
            servico.lancar(
                dados(
                    contratoObra48EmPartes,
                    "04/00004257329-3",
                    18,
                    46,
                    LocalDate.of(2026, 5, 1),
                    new BigDecimal("22553.90"))))
        .isInstanceOfSatisfying(
            ValidacaoDespesaException.class,
            ex -> {
              assertThat(ex.mensagensPorCampo()).containsKey("totalParcelas");
              assertThat(ex.mensagensPorCampo().get("totalParcelas").get(0)).contains("48");
            });
  }

  @Test
  void b06_bloqueiaParcelaRepetidaNoMesmoContratoELiberaAposCancelamento() {
    Despesa parcela22 =
        servico.lancar(
            dados(
                contratoMonitoramento36,
                "NF-P22-A",
                22,
                36,
                LocalDate.of(2026, 10, 1),
                new BigDecimal("6500.00")));

    // Outra despesa tentando lançar a mesma parcela 22/36 no mesmo contrato é bloqueada.
    assertThatThrownBy(() ->
            servico.lancar(
                dados(
                    contratoMonitoramento36,
                    "NF-P22-B",
                    22,
                    36,
                    LocalDate.of(2026, 11, 1),
                    new BigDecimal("6500.00"))))
        .isInstanceOfSatisfying(
            ValidacaoDespesaException.class,
            ex -> {
              assertThat(ex.getViolacoes()).extracting(ViolacaoRegra::regra).containsExactly("B06");
              assertThat(ex.mensagensPorCampo()).containsKey("parcela");
            });

    // Cancelando a primeira, a parcela 22/36 volta a ficar liberada.
    parcela22.cancelar("Lançada no mês errado");
    despesas.flush();

    Despesa relancada =
        servico.lancar(
            dados(
                contratoMonitoramento36,
                "NF-P22-B",
                22,
                36,
                LocalDate.of(2026, 11, 1),
                new BigDecimal("6500.00")));
    assertThat(relancada.getId()).isNotNull();
  }

  @Test
  void b06_D0343_D0366_contratoEmPartesPermiteDuasPartesNaMesmaCompetenciaMasBloqueiaEmOutra() {
    LocalDate jun2026 = LocalDate.of(2026, 6, 1);
    LocalDate jul2026 = LocalDate.of(2026, 7, 1);

    // D0343 e D0366: duas partes da parcela 19/48 na mesma competência 06/2026.
    Despesa parte1 =
        servico.lancar(
            dados(contratoObra48EmPartes, "NF-OBRA-1", 19, 48, jun2026, new BigDecimal("2628.39")));
    Despesa parte2 =
        servico.lancar(
            dados(
                contratoObra48EmPartes, "NF-OBRA-2", 19, 48, jun2026, new BigDecimal("22818.20")));
    assertThat(parte1.getId()).isNotNull();
    assertThat(parte2.getId()).isNotNull();

    // Repetir a parcela 19/48 em outra competência (07/2026) continua sendo bloqueado.
    assertThatThrownBy(() ->
            servico.lancar(
                dados(
                    contratoObra48EmPartes,
                    "NF-OBRA-3",
                    19,
                    48,
                    jul2026,
                    new BigDecimal("2628.39"))))
        .isInstanceOfSatisfying(
            ValidacaoDespesaException.class,
            ex -> assertThat(ex.mensagensPorCampo()).containsKey("parcela"));
  }

  @Test
  void b06_contratoSemParcelasTotaisEEdicaoDaPropriaDespesaPassamSemErro() {
    // Contrato mensal contínuo (parcelasTotais == null) aceita 1/1 repetidamente em cada mês.
    servico.lancar(
        dados(
            contratoContinuoSemTotal,
            "NF-CONT-1",
            1,
            1,
            LocalDate.of(2026, 10, 1),
            new BigDecimal("73211.08")));
    servico.lancar(
        dados(
            contratoContinuoSemTotal,
            "NF-CONT-2",
            1,
            1,
            LocalDate.of(2026, 11, 1),
            new BigDecimal("73211.08")));

    // Edição da própria despesa (despesaId != null) não acusa repetição contra si mesma.
    Despesa p23 =
        servico.lancar(
            dados(
                contratoMonitoramento36,
                "NF-P23",
                23,
                36,
                LocalDate.of(2026, 10, 1),
                new BigDecimal("6500.00")));
    despesas.flush();

    ContextoDespesa edicaoPropria =
        new ContextoDespesa(
            p23.getId(),
            p23,
            StatusDespesa.LANCADA,
            p23.getDataLancamento(),
            fornecedor,
            categoria,
            contratoMonitoramento36,
            null,
            p23.getDescricao(),
            p23.getCompetencia(),
            p23.getNfNumero(),
            p23.getNfData(),
            23,
            36,
            p23.getVencimento(),
            null,
            FormaPagamento.BOLETO,
            OrigemRecurso.PREVISAO_ORCAMENTARIA,
            new BigDecimal("6500.00"),
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            new BigDecimal("6500.00"),
            TipoGasto.FIXO,
            null,
            List.of(),
            false);

    assertThat(b06.codigo()).isEqualTo("B06");
    assertThat(b06.avaliar(edicaoPropria)).isEmpty();
  }
}
