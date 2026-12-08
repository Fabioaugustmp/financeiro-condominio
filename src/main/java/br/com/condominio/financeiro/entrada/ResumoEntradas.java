package br.com.condominio.financeiro.entrada;

import java.math.BigDecimal;
import java.util.List;

/**
 * Resumo de entradas separando receitas reais de adiantamentos da garantidora (dívida; FIN-046).
 */
public record ResumoEntradas(
    List<Entrada> entradas,
    BigDecimal totalReceitas,
    BigDecimal totalDividas,
    BigDecimal totalGeral) {}
