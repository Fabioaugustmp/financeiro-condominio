package br.com.condominio.financeiro.despesa;

/** Alteração pontual de um campo registrada na linha do tempo de auditoria (FIN-060). */
public record MudancaCampo(String campo, String antes, String depois) {}
