package br.com.condominio.financeiro.despesa.regras;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.condominio.financeiro.despesa.FormaPagamento;
import br.com.condominio.financeiro.despesa.OrigemRecurso;
import br.com.condominio.financeiro.despesa.StatusDespesa;
import br.com.condominio.financeiro.despesa.TipoGasto;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Testes unitários da FIN-024: execução de múltiplas regras e agregação de violações por campo. */
class ValidadorDespesaTest {

  private static ContextoDespesa contextoExemplo() {
    return new ContextoDespesa(
        null,
        null,
        StatusDespesa.LANCADA,
        LocalDate.of(2026, 11, 16),
        null,
        null,
        null,
        null,
        "Despesa de teste",
        LocalDate.of(2026, 11, 1),
        "123",
        LocalDate.of(2026, 11, 10),
        1,
        1,
        LocalDate.of(2026, 11, 20),
        null,
        FormaPagamento.BOLETO,
        OrigemRecurso.SALDO_EM_CONTA,
        new BigDecimal("100.00"),
        BigDecimal.ZERO,
        BigDecimal.ZERO,
        new BigDecimal("100.00"),
        TipoGasto.EVENTUAL,
        null,
        List.of(),
        false);
  }

  @Test
  void executaDuasRegrasFalsasEAgregaViolacoesPorCampo() {
    RegraBloqueio regraValor =
        new RegraBloqueio() {
          @Override
          public String codigo() {
            return "B01";
          }

          @Override
          public List<ViolacaoRegra> avaliar(ContextoDespesa contexto) {
            return List.of(
                new ViolacaoRegra(
                    "B01",
                    "valorLiquido",
                    "Informe um valor líquido maior que zero antes de salvar."),
                new ViolacaoRegra(
                    "B01",
                    "nfNumero",
                    "Esta NF já foi lançada para este fornecedor nesta parcela."));
          }
        };

    RegraBloqueio regraContrato =
        new RegraBloqueio() {
          @Override
          public String codigo() {
            return "B11";
          }

          @Override
          public List<ViolacaoRegra> avaliar(ContextoDespesa contexto) {
            return List.of(
                new ViolacaoRegra(
                    "B11",
                    "valorLiquido",
                    "O valor difere mais de 1% do contrato. Informe a justificativa."),
                new ViolacaoRegra(
                    "B11", "parcela", "A parcela precisa ficar entre 1 e o total de parcelas."));
          }
        };

    ValidadorDespesa validador = new ValidadorDespesa(List.of(regraValor, regraContrato));

    Map<String, List<String>> porCampo = validador.avaliarPorCampo(contextoExemplo());

    assertThat(porCampo).containsOnlyKeys("valorLiquido", "nfNumero", "parcela");
    assertThat(porCampo.get("valorLiquido"))
        .containsExactly(
            "Informe um valor líquido maior que zero antes de salvar.",
            "O valor difere mais de 1% do contrato. Informe a justificativa.");
    assertThat(porCampo.get("nfNumero"))
        .containsExactly("Esta NF já foi lançada para este fornecedor nesta parcela.");
    assertThat(porCampo.get("parcela"))
        .containsExactly("A parcela precisa ficar entre 1 e o total de parcelas.");

    assertThatThrownBy(() -> validador.validar(contextoExemplo()))
        .isInstanceOfSatisfying(
            ValidacaoDespesaException.class,
            ex -> {
              assertThat(ex.getViolacoes()).hasSize(4);
              assertThat(ex.mensagensPorCampo()).isEqualTo(porCampo);
            });
  }

  @Test
  void naoLancaExcecaoQuandoNenhumaRegraEncontraViolacao() {
    RegraBloqueio regraOk =
        new RegraBloqueio() {
          @Override
          public String codigo() {
            return "B99";
          }

          @Override
          public List<ViolacaoRegra> avaliar(ContextoDespesa contexto) {
            return List.of();
          }
        };

    ValidadorDespesa validador = new ValidadorDespesa(List.of(regraOk));

    assertThat(validador.avaliar(contextoExemplo())).isEmpty();
    assertThatCode(() -> validador.validar(contextoExemplo())).doesNotThrowAnyException();
  }
}
