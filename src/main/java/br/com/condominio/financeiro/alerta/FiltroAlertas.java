package br.com.condominio.financeiro.alerta;

import br.com.condominio.financeiro.comum.lista.Ordenacao;

/**
 * Filtros da lista de alertas (FIN-100). {@code situacao}: {@code pendentes}, {@code respondidos}
 * ou vazio (todos). {@code busca} procura no código da despesa, no fornecedor e no texto do alerta.
 */
public record FiltroAlertas(String situacao, String regra, String busca) {

  public static final String PENDENTES = "pendentes";
  public static final String RESPONDIDOS = "respondidos";

  /** Colunas ordenáveis. Padrão: alerta mais recente primeiro. */
  public static final Ordenacao ORDENACAO =
      Ordenacao.decrescentePor("criado")
          .colunaDecrescente("criado", "Criado em", "criadoEm")
          .coluna("despesa", "Despesa", "despesa.codigo")
          .coluna("fornecedor", "Fornecedor", "despesa.fornecedor.nome")
          .coluna("regra", "Regra", "regra")
          .colunaDecrescente("respondido", "Respondido em", "respondidoEm")
          .desempate("id");

  /** Situação reconhecida ou {@code null}. */
  public String situacaoValida() {
    if (PENDENTES.equals(situacao) || RESPONDIDOS.equals(situacao)) {
      return situacao;
    }
    return null;
  }

  public String regraValida() {
    return regra == null || regra.isBlank() ? null : regra.strip();
  }
}
