package br.com.condominio.financeiro.armazenamento;

/**
 * Resultado do armazenamento. A chave é o nome interno gerado (o nome original não vai para o
 * disco); o SHA-256 identifica o conteúdo e permite achar o mesmo arquivo em duas despesas (A10).
 */
public record ArquivoArmazenado(
    String chave, String nomeOriginal, String tipo, long tamanho, String sha256) {}
