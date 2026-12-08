package br.com.condominio.financeiro.despesa.regras;

import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.StatusDespesa;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Regra B10: depois de {@code APROVADA} (incluindo {@code PAGA} e {@code CONCILIADA}), apenas
 * {@code data_pagamento}, {@code conta} e comprovantes de pagamento podem mudar (ESPECIFICACAO,
 * seção 3).
 */
@Component
@Order(10)
public class RegraB10CamposTravadosAposAprovacao implements RegraBloqueio {

  private static final List<StatusDespesa> STATUS_TRAVADOS =
      List.of(StatusDespesa.APROVADA, StatusDespesa.PAGA, StatusDespesa.CONCILIADA);

  @Override
  public String codigo() {
    return "B10";
  }

  @Override
  public List<ViolacaoRegra> avaliar(ContextoDespesa contexto) {
    Despesa anterior = contexto.anterior();
    if (anterior == null || !STATUS_TRAVADOS.contains(anterior.getStatus())) {
      return List.of();
    }
    List<ViolacaoRegra> violacoes = new ArrayList<>();
    Long fornecedorNovo = contexto.fornecedor() == null ? null : contexto.fornecedor().getId();
    Long categoriaNova = contexto.categoria() == null ? null : contexto.categoria().getId();
    Long contratoAnterior = anterior.getContrato() == null ? null : anterior.getContrato().getId();
    Long contratoNovo = contexto.contrato() == null ? null : contexto.contrato().getId();

    verificarIgual(
        violacoes, "fornecedorId", "Fornecedor", anterior.getFornecedor().getId(), fornecedorNovo);
    verificarIgual(
        violacoes, "categoriaId", "Categoria", anterior.getCategoria().getId(), categoriaNova);
    verificarIgual(violacoes, "contratoId", "Contrato", contratoAnterior, contratoNovo);
    verificarIgual(
        violacoes,
        "descricao",
        "Descrição",
        normalizar(anterior.getDescricao()),
        normalizar(contexto.descricao()));
    verificarIgual(
        violacoes, "competencia", "Competência", anterior.getCompetencia(), contexto.competencia());
    verificarIgual(
        violacoes,
        "nfNumero",
        "Número da NF",
        normalizar(anterior.getNfNumero()),
        normalizar(contexto.nfNumero()));
    verificarIgual(violacoes, "nfData", "Data da NF", anterior.getNfData(), contexto.nfData());
    verificarIgual(violacoes, "parcela", "Parcela", anterior.getParcela(), contexto.parcela());
    verificarIgual(
        violacoes,
        "totalParcelas",
        "Total de parcelas",
        anterior.getTotalParcelas(),
        contexto.totalParcelas());
    verificarIgual(
        violacoes, "vencimento", "Vencimento", anterior.getVencimento(), contexto.vencimento());
    verificarIgual(
        violacoes,
        "formaPagamento",
        "Forma de pagamento",
        anterior.getFormaPagamento(),
        contexto.formaPagamento());
    verificarIgual(
        violacoes,
        "origemRecurso",
        "Origem do recurso",
        anterior.getOrigemRecurso(),
        contexto.origemRecurso());
    verificarValorIgual(
        violacoes,
        "valorLiquido",
        "Valor líquido",
        anterior.getValorLiquido(),
        contexto.valorLiquido());
    verificarValorIgual(
        violacoes, "issRetido", "ISS retido", anterior.getIssRetido(), contexto.issRetido());
    verificarValorIgual(
        violacoes,
        "federalRetido",
        "Imposto federal retido",
        anterior.getFederalRetido(),
        contexto.federalRetido());
    verificarValorIgual(
        violacoes, "valorTotal", "Valor total", anterior.getValorTotal(), contexto.valorTotal());
    verificarIgual(
        violacoes, "tipoGasto", "Tipo de gasto", anterior.getTipoGasto(), contexto.tipoGasto());
    verificarIgual(
        violacoes,
        "justificativaValor",
        "Justificativa de valor",
        normalizar(anterior.getJustificativaValor()),
        normalizar(contexto.justificativaValor()));
    return violacoes;
  }

  private void verificarIgual(
      List<ViolacaoRegra> violacoes, String campo, String rotulo, Object antes, Object depois) {
    if (!Objects.equals(antes, depois)) {
      violacoes.add(
          new ViolacaoRegra(
              codigo(),
              campo,
              rotulo
                  + " não pode ser alterado depois da aprovação. Apenas data de pagamento, conta e comprovantes de pagamento podem mudar."));
    }
  }

  private void verificarValorIgual(
      List<ViolacaoRegra> violacoes,
      String campo,
      String rotulo,
      BigDecimal antes,
      BigDecimal depois) {
    BigDecimal a = antes == null ? BigDecimal.ZERO : antes;
    BigDecimal d = depois == null ? BigDecimal.ZERO : depois;
    if (a.compareTo(d) != 0) {
      violacoes.add(
          new ViolacaoRegra(
              codigo(),
              campo,
              rotulo
                  + " não pode ser alterado depois da aprovação. Apenas data de pagamento, conta e comprovantes de pagamento podem mudar."));
    }
  }

  private static String normalizar(String texto) {
    return texto == null || texto.isBlank() ? null : texto.trim();
  }
}
