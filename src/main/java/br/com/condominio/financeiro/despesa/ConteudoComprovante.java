package br.com.condominio.financeiro.despesa;

/** Comprovante carregado do armazenamento privado para entrega autenticada (FIN-018/FIN-032). */
public record ConteudoComprovante(Comprovante comprovante, byte[] conteudo) {}
