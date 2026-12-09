package br.com.condominio.financeiro.relatorio;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Despesa paga com origem fundo de reserva listada no relatório (FIN-064). */
public record DespesaFundoReserva(
    Long id,
    String codigo,
    LocalDate dataPagamento,
    String fornecedorNome,
    String categoriaNome,
    String descricao,
    BigDecimal valorLiquido) {}
