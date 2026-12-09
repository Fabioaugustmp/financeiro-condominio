package br.com.condominio.financeiro.transparencia;

/** Link público para comprovante de despesa de mês assinado (FIN-067). */
public record ComprovantePublico(String rotulo, String url, boolean externo) {}
