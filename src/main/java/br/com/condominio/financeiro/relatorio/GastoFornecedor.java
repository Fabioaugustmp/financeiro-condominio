package br.com.condominio.financeiro.relatorio;

import java.math.BigDecimal;

/** Gasto acumulado de um fornecedor nos últimos 12 meses (FIN-065). */
public record GastoFornecedor(
    Long fornecedorId,
    String fornecedorNome,
    int quantidadeDespesas,
    BigDecimal totalLiquido,
    BigDecimal totalBruto,
    BigDecimal percentualDoTotal) {}
