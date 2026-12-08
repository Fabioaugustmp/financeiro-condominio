package br.com.condominio.financeiro.extrato;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Resultado estruturado da leitura de um arquivo OFX 1.x (SGML) ou 2.x (XML) (FIN-049). */
public record OfxExtrato(
    String acctId,
    LocalDate dataInicio,
    LocalDate dataFim,
    BigDecimal saldoFinal,
    LocalDate dataSaldoFinal,
    List<OfxTransacao> transacoes) {}
