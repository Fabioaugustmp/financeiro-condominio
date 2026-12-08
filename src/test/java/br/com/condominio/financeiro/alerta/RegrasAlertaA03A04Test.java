package br.com.condominio.financeiro.alerta;

import static org.assertj.core.api.Assertions.assertThat;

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
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaDados;
import br.com.condominio.financeiro.despesa.DespesaRepository;
import br.com.condominio.financeiro.despesa.FormaPagamento;
import br.com.condominio.financeiro.despesa.OrigemRecurso;
import br.com.condominio.financeiro.despesa.StatusDespesa;
import br.com.condominio.financeiro.despesa.TipoGasto;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

/**
 * Testes das regras A03 (valor recorrente fora de média ± 2 desvios com ≥ 6 ocorrências) e A04
 * (reajuste sem registro no contrato: Guardia, síndico, Otis e advogado — ACHADOS.md) — FIN-036.
 */
@Transactional
class RegrasAlertaA03A04Test extends IntegracaoTest {

  @Autowired RegraA03ValorForaDaFaixaRecorrente a03;
  @Autowired RegraA04ReajusteSemRegistroNoContrato a04;
  @Autowired DespesaRepository despesas;
  @Autowired ContratoRepository contratos;
  @Autowired FornecedorRepository fornecedores;
  @Autowired CategoriaRepository categorias;

  private int seq = 9000;

  private Despesa gravar(
      Fornecedor forn,
      Categoria cat,
      Contrato contrato,
      LocalDate competencia,
      BigDecimal valorTotal) {
    DespesaDados dados =
        new DespesaDados(
            forn.getId(),
            cat.getId(),
            contrato == null ? null : contrato.getId(),
            "Despesa recorrente " + competencia,
            competencia,
            null,
            competencia.plusDays(1),
            1,
            1,
            competencia.plusDays(10),
            competencia.plusDays(10),
            FormaPagamento.BOLETO,
            null,
            OrigemRecurso.PREVISAO_ORCAMENTARIA,
            valorTotal,
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            TipoGasto.FIXO,
            null,
            List.of());
    return despesas.saveAndFlush(
        Despesa.nova(
            "D" + (++seq),
            competencia.plusDays(1),
            null,
            forn,
            cat,
            contrato,
            null,
            dados,
            valorTotal,
            StatusDespesa.MIGRADA));
  }

  @Test
  void a03_disparaApenasComMinimoDeSeisOcorrenciasEForaDeMediaMaisOuMenosDoisDesvios() {
    assertThat(a03.codigo()).isEqualTo("A03");
    Categoria energia =
        categorias.save(Categoria.nova("Energia A03", GrupoCategoria.ORDINARIA, false));
    Fornecedor eq =
        fornecedores.save(
            Fornecedor.novo(
                new FornecedorDados(
                    "Equatorial A03",
                    null,
                    TipoFornecedor.PJ,
                    energia.getId(),
                    null,
                    SituacaoFornecedor.ATIVO),
                energia,
                SituacaoFornecedor.ATIVO));

    // Apenas 5 ocorrências anteriores: ainda não dispara mesmo com pico.
    BigDecimal[] cinco = {
      new BigDecimal("1000.00"),
      new BigDecimal("1020.00"),
      new BigDecimal("980.00"),
      new BigDecimal("1010.00"),
      new BigDecimal("990.00")
    };
    for (int i = 0; i < cinco.length; i++) {
      gravar(eq, energia, null, LocalDate.of(2025, 11, 1).plusMonths(i), cinco[i]);
    }
    Despesa picoComCinco =
        gravar(eq, energia, null, LocalDate.of(2026, 4, 1), new BigDecimal("2500.00"));
    assertThat(a03.avaliar(picoComCinco)).isEmpty();
    despesas.delete(picoComCinco);
    despesas.flush();

    // 6ª ocorrência normal (média ≈ 1000, desvio ≈ 12,9): valor dentro da faixa não dispara.
    gravar(eq, energia, null, LocalDate.of(2026, 4, 1), new BigDecimal("1000.00"));
    Despesa normal = gravar(eq, energia, null, LocalDate.of(2026, 5, 1), new BigDecimal("1015.00"));
    assertThat(a03.avaliar(normal)).isEmpty();

    // Valor bem acima de média + 2 desvios dispara A03.
    Despesa fora = gravar(eq, energia, null, LocalDate.of(2026, 6, 1), new BigDecimal("1350.00"));
    assertThat(a03.avaliar(fora))
        .hasSize(1)
        .first()
        .satisfies(alerta -> assertThat(alerta.regra()).isEqualTo("A03"));
  }

  @ParameterizedTest(name = "A04 dispara para {0} de {1} para {2} em {3}")
  @CsvSource({
    "Guardia Administração e Serviços, 66675.00, 73211.08, 2025-12-01, 2026-01-01",
    "Síndico (honorários e reembolsos), 4554.00, 4863.00, 2025-12-01, 2026-01-01",
    "Elevadores Otis, 2045.02, 2136.26, 2025-11-01, 2025-12-01",
    "Advogado do condomínio, 1400.00, 1500.00, 2026-02-01, 2026-03-01"
  })
  void a04_disparaParaGuardiaSindicoOtisEAdvogadoSemReajusteRegistradoNoContrato(
      String nomeFornecedor,
      BigDecimal valorAntes,
      BigDecimal valorDepois,
      LocalDate mesAntes,
      LocalDate mesDepois) {
    assertThat(a04.codigo()).isEqualTo("A04");
    Categoria cat =
        categorias.save(
            Categoria.nova("Cat A04 " + nomeFornecedor, GrupoCategoria.ORDINARIA, false));
    Fornecedor forn =
        fornecedores.save(
            Fornecedor.novo(
                new FornecedorDados(
                    nomeFornecedor + " A04",
                    null,
                    TipoFornecedor.PJ,
                    cat.getId(),
                    null,
                    SituacaoFornecedor.ATIVO),
                cat,
                SituacaoFornecedor.ATIVO));
    Contrato contratoSemReajuste =
        contratos.save(
            Contrato.novo(
                new ContratoDados(
                    forn.getId(),
                    cat.getId(),
                    "Contrato " + nomeFornecedor,
                    valorDepois,
                    null,
                    null,
                    null,
                    null,
                    null,
                    false,
                    SituacaoContrato.VIGENTE,
                    null),
                forn,
                cat));

    gravar(forn, cat, contratoSemReajuste, mesAntes, valorAntes);
    Despesa reajustada = gravar(forn, cat, contratoSemReajuste, mesDepois, valorDepois);

    List<AlertaDetectado> detectados = a04.avaliar(reajustada);
    assertThat(detectados)
        .hasSize(1)
        .first()
        .satisfies(alerta -> {
          assertThat(alerta.regra()).isEqualTo("A04");
          assertThat(alerta.mensagem()).contains("sem reajuste registrado");
        });
  }

  @Test
  void a04_permiteReajusteNaDataBaseRegistradaMasDisparaForaDaDataBase() {
    Categoria cat =
        categorias.save(Categoria.nova("Cat A04 Base", GrupoCategoria.ORDINARIA, false));
    Fornecedor forn =
        fornecedores.save(
            Fornecedor.novo(
                new FornecedorDados(
                    "Fornecedor DataBase A04",
                    null,
                    TipoFornecedor.PJ,
                    cat.getId(),
                    null,
                    SituacaoFornecedor.ATIVO),
                cat,
                SituacaoFornecedor.ATIVO));
    Contrato contratoComDataBaseJaneiro =
        contratos.save(
            Contrato.novo(
                new ContratoDados(
                    forn.getId(),
                    cat.getId(),
                    "Contrato com IPCA em janeiro",
                    new BigDecimal("66675.00"),
                    null,
                    LocalDate.of(2025, 1, 1),
                    null,
                    "IPCA",
                    LocalDate.of(2026, 1, 1),
                    false,
                    SituacaoContrato.VIGENTE,
                    null),
                forn,
                cat));

    gravar(
        forn,
        cat,
        contratoComDataBaseJaneiro,
        LocalDate.of(2025, 12, 1),
        new BigDecimal("66675.00"));
    Despesa emJaneiro =
        gravar(
            forn,
            cat,
            contratoComDataBaseJaneiro,
            LocalDate.of(2026, 1, 1),
            new BigDecimal("73211.08"));
    assertThat(a04.avaliar(emJaneiro)).isEmpty();

    Despesa foraDaDataBase =
        gravar(
            forn,
            cat,
            contratoComDataBaseJaneiro,
            LocalDate.of(2026, 5, 1),
            new BigDecimal("80000.00"));
    assertThat(a04.avaliar(foraDaDataBase))
        .hasSize(1)
        .first()
        .satisfies(alerta -> assertThat(alerta.mensagem()).contains("fora da data-base"));
  }
}
