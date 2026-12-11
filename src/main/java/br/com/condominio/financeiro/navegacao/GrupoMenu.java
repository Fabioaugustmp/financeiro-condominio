package br.com.condominio.financeiro.navegacao;

import java.util.List;

/** Grupo do menu lateral. Rótulo nulo: itens soltos, sem título (caso do Início). */
public record GrupoMenu(String rotulo, List<ItemMenu> itens) {}
