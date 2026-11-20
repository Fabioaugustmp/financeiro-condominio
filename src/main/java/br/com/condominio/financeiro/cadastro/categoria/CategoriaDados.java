package br.com.condominio.financeiro.cadastro.categoria;

/** Dados de uma categoria, vindos do formulário. */
public record CategoriaDados(
    String nome, GrupoCategoria grupo, boolean permiteFundoReserva, boolean ativa) {}
