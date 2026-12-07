package br.com.condominio.financeiro.despesa;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Dados de entrada para lançar uma despesa. {@code valorTotal} nunca vem do chamador. */
public record DespesaDados(
    Long fornecedorId,
    Long categoriaId,
    Long contratoId,
    String descricao,
    LocalDate competencia,
    String nfNumero,
    LocalDate nfData,
    int parcela,
    int totalParcelas,
    LocalDate vencimento,
    LocalDate dataPagamento,
    FormaPagamento formaPagamento,
    Long contaId,
    OrigemRecurso origemRecurso,
    BigDecimal valorLiquido,
    BigDecimal issRetido,
    BigDecimal federalRetido,
    TipoGasto tipoGasto,
    String justificativaValor,
    List<AnexoComprovante> comprovantes) {}
