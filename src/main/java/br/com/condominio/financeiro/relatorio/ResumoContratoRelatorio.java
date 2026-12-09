package br.com.condominio.financeiro.relatorio;

import br.com.condominio.financeiro.cadastro.contrato.SituacaoContrato;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Contrato com valor de referência, reajuste observado x registrado e parcelas restantes (FIN-065).
 */
public record ResumoContratoRelatorio(
    Long contratoId,
    String fornecedorNome,
    String objeto,
    String categoriaNome,
    SituacaoContrato situacao,
    BigDecimal valorReferencia,
    BigDecimal reajusteValorAnterior,
    BigDecimal reajusteValorAtual,
    BigDecimal reajustePercentual,
    LocalDate reajusteCompetencia,
    String reajusteObservadoTexto,
    String reajusteRegistradoTexto,
    boolean reajusteSemRegistro,
    Integer parcelasPagas,
    Integer parcelasTotais,
    Integer parcelasRestantes) {}
