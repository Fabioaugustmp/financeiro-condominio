package br.com.condominio.financeiro.cadastro.fornecedor;

import java.time.OffsetDateTime;

/** Linha do histórico de alterações de um fornecedor (Hibernate Envers). */
public record HistoricoFornecedor(
    long revisao,
    OffsetDateTime momento,
    String autor,
    String acao,
    String nome,
    String documento,
    TipoFornecedor tipo,
    String categoriaPadrao,
    String chavePix,
    SituacaoFornecedor situacao) {}
