package br.com.condominio.financeiro.cadastro.conta;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Dados de uma conta vindos do formulário. */
public record ContaDados(
    String nome,
    String banco,
    String agencia,
    String numero,
    TipoConta tipo,
    BigDecimal saldoInicial,
    LocalDate dataSaldoInicial) {}
