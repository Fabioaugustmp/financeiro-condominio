package br.com.condominio.financeiro.alerta;

/** Alerta produzido por uma regra A01–A10 ao avaliar uma despesa. */
public record AlertaDetectado(String regra, String mensagem) {}
