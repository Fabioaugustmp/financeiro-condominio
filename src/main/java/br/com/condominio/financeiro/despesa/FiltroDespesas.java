package br.com.condominio.financeiro.despesa;

import br.com.condominio.financeiro.comum.lista.Ordenacao;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;

/**
 * Filtros da listagem de despesas (FIN-031, FIN-100). {@code busca} procura no código, no
 * fornecedor, na descrição e no número da NF, sem diferença de acento nem de maiúscula.
 */
public record FiltroDespesas(
    String mes,
    Long fornecedorId,
    Long categoriaId,
    StatusDespesa status,
    OrigemRecurso origem,
    boolean comAlerta,
    String busca) {

  /** Colunas ordenáveis da lista de despesas. Padrão: competência mais recente primeiro. */
  public static final Ordenacao ORDENACAO =
      Ordenacao.decrescentePor("competencia")
          .colunaDecrescente("competencia", "Competência", "competencia", "dataLancamento")
          .colunaDecrescente("vencimento", "Vencimento", "vencimento")
          .colunaDecrescente("valor", "Valor total", "valorTotal")
          .coluna("fornecedor", "Fornecedor", "fornecedor.nome")
          .coluna("codigo", "Código", "codigo")
          .coluna("categoria", "Categoria", "categoria.nome")
          .coluna("status", "Status", "status")
          .desempate("id");

  public LocalDate competencia() {
    if (mes == null || mes.isBlank()) {
      return null;
    }
    try {
      return YearMonth.parse(mes.trim()).atDay(1);
    } catch (DateTimeParseException e) {
      return null;
    }
  }

  /** Mês válido no formato da URL ({@code 2026-10}) ou {@code null}. */
  public String mesValido() {
    LocalDate c = competencia();
    return c == null ? null : YearMonth.from(c).toString();
  }
}
