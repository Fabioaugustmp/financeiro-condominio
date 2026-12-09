package br.com.condominio.financeiro.relatorio;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

/** Resultado do relatório Fornecedores e contratos em 12 meses (FIN-065). */
public record RelatorioFornecedoresContratos(
    YearMonth inicio,
    YearMonth fim,
    BigDecimal totalGasto12Meses,
    List<GastoFornecedor> fornecedores,
    List<ResumoContratoRelatorio> contratos) {}
