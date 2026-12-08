package br.com.condominio.financeiro.despesa.regras;

import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.conta.Conta;
import br.com.condominio.financeiro.cadastro.contrato.Contrato;
import br.com.condominio.financeiro.cadastro.fornecedor.Fornecedor;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaDados;
import br.com.condominio.financeiro.despesa.FormaPagamento;
import br.com.condominio.financeiro.despesa.OrigemRecurso;
import br.com.condominio.financeiro.despesa.StatusDespesa;
import br.com.condominio.financeiro.despesa.TipoComprovante;
import br.com.condominio.financeiro.despesa.TipoGasto;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Dados completos de uma despesa submetidos às regras de bloqueio (B01–B11). Na criação, {@code
 * despesaId} e {@code anterior} são nulos; na edição, {@code anterior} traz o estado antes da
 * mudança (usado por B09 e B10).
 */
public record ContextoDespesa(
    Long despesaId,
    Despesa anterior,
    StatusDespesa statusAlvo,
    LocalDate dataLancamento,
    Fornecedor fornecedor,
    Categoria categoria,
    Contrato contrato,
    Conta conta,
    String descricao,
    LocalDate competencia,
    String nfNumero,
    LocalDate nfData,
    int parcela,
    int totalParcelas,
    LocalDate vencimento,
    LocalDate dataPagamento,
    FormaPagamento formaPagamento,
    OrigemRecurso origemRecurso,
    BigDecimal valorLiquido,
    BigDecimal issRetido,
    BigDecimal federalRetido,
    BigDecimal valorTotal,
    TipoGasto tipoGasto,
    String justificativaValor,
    List<TipoComprovante> tiposComprovante,
    boolean geradaPeloExtrato) {

  public ContextoDespesa {
    tiposComprovante = tiposComprovante == null ? List.of() : List.copyOf(tiposComprovante);
  }

  public static ContextoDespesa paraNova(
      LocalDate dataLancamento,
      Fornecedor fornecedor,
      Categoria categoria,
      Contrato contrato,
      Conta conta,
      DespesaDados dados,
      BigDecimal valorTotal,
      StatusDespesa statusAlvo,
      List<TipoComprovante> tiposComprovante) {
    return criarNovo(
        dataLancamento,
        fornecedor,
        categoria,
        contrato,
        conta,
        dados,
        valorTotal,
        statusAlvo,
        tiposComprovante,
        false);
  }

  /** Contexto para tarifa bancária gerada a partir do extrato (exceção documentada à regra B08). */
  public static ContextoDespesa paraTarifaExtrato(
      LocalDate dataLancamento,
      Fornecedor fornecedor,
      Categoria categoria,
      Conta conta,
      DespesaDados dados,
      BigDecimal valorTotal) {
    return criarNovo(
        dataLancamento,
        fornecedor,
        categoria,
        null,
        conta,
        dados,
        valorTotal,
        StatusDespesa.LANCADA,
        List.of(),
        true);
  }

  private static ContextoDespesa criarNovo(
      LocalDate dataLancamento,
      Fornecedor fornecedor,
      Categoria categoria,
      Contrato contrato,
      Conta conta,
      DespesaDados dados,
      BigDecimal valorTotal,
      StatusDespesa statusAlvo,
      List<TipoComprovante> tiposComprovante,
      boolean geradaPeloExtrato) {
    return new ContextoDespesa(
        null,
        null,
        statusAlvo,
        dataLancamento,
        fornecedor,
        categoria,
        contrato,
        conta,
        dados.descricao(),
        dados.competencia() == null ? null : dados.competencia().withDayOfMonth(1),
        dados.nfNumero() == null || dados.nfNumero().isBlank() ? null : dados.nfNumero().trim(),
        dados.nfData(),
        dados.parcela(),
        dados.totalParcelas(),
        dados.vencimento(),
        dados.dataPagamento(),
        dados.formaPagamento(),
        dados.origemRecurso(),
        dados.valorLiquido(),
        dados.issRetido() == null ? BigDecimal.ZERO : dados.issRetido(),
        dados.federalRetido() == null ? BigDecimal.ZERO : dados.federalRetido(),
        valorTotal,
        dados.tipoGasto(),
        dados.justificativaValor(),
        tiposComprovante,
        geradaPeloExtrato);
  }

  public static ContextoDespesa paraEdicao(
      Despesa anterior,
      Fornecedor fornecedor,
      Categoria categoria,
      Contrato contrato,
      Conta conta,
      DespesaDados dados,
      BigDecimal valorTotal,
      StatusDespesa statusAlvo,
      List<TipoComprovante> tiposComprovante) {
    return new ContextoDespesa(
        anterior.getId(),
        anterior,
        statusAlvo,
        anterior.getDataLancamento(),
        fornecedor,
        categoria,
        contrato,
        conta,
        dados.descricao(),
        dados.competencia() == null ? null : dados.competencia().withDayOfMonth(1),
        dados.nfNumero() == null || dados.nfNumero().isBlank() ? null : dados.nfNumero().trim(),
        dados.nfData(),
        dados.parcela(),
        dados.totalParcelas(),
        dados.vencimento(),
        dados.dataPagamento(),
        dados.formaPagamento(),
        dados.origemRecurso(),
        dados.valorLiquido(),
        dados.issRetido() == null ? BigDecimal.ZERO : dados.issRetido(),
        dados.federalRetido() == null ? BigDecimal.ZERO : dados.federalRetido(),
        valorTotal,
        dados.tipoGasto(),
        dados.justificativaValor(),
        tiposComprovante,
        false);
  }
}
