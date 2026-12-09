package br.com.condominio.financeiro.transparencia;

import java.math.BigDecimal;

/** Contrato vigente exibido no painel público dos moradores (FIN-067). */
public record ContratoPublico(
    String fornecedorNome,
    String objeto,
    BigDecimal valorMensal,
    String ultimoReajuste,
    Integer parcelasRestantes) {}
