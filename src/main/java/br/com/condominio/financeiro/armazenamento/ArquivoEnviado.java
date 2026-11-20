package br.com.condominio.financeiro.armazenamento;

/** Arquivo recebido do usuário, antes da validação. */
public record ArquivoEnviado(String nomeOriginal, byte[] conteudo) {}
