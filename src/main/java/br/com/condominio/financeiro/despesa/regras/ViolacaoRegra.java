package br.com.condominio.financeiro.despesa.regras;

/** Violação de uma regra de bloqueio (B01–B11), associada a um campo do formulário. */
public record ViolacaoRegra(String regra, String campo, String mensagem) {}
