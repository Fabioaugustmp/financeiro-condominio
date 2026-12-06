package br.com.condominio.financeiro.comum;

import java.time.OffsetDateTime;

/** Uma revisão do Envers para uma entidade auditada, pronta para exibição ou mapeamento. */
public record RevisaoEntidade<T>(
    long numero, OffsetDateTime momento, String autor, String acao, T estado) {}
