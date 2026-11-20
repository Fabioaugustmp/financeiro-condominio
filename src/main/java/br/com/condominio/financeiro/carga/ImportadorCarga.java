package br.com.condominio.financeiro.carga;

/**
 * Um importador da carga inicial. Idempotente: rodar de novo não duplica (chave natural). Cada
 * importador é um bean; o perfil {@code carga} roda todos e grava o resumo no log.
 */
public interface ImportadorCarga {

  String nome();

  ResumoImportacao importar();
}
