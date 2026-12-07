package br.com.condominio.financeiro.despesa.regras;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Lançada pelo {@link ValidadorDespesa} quando uma ou mais regras de bloqueio impedem salvar a
 * despesa. Agrupa todas as violações por campo para exibição direta no formulário.
 */
public class ValidacaoDespesaException extends RuntimeException {

  private final List<ViolacaoRegra> violacoes;

  public ValidacaoDespesaException(List<ViolacaoRegra> violacoes) {
    super(construirMensagem(violacoes));
    if (violacoes == null || violacoes.isEmpty()) {
      throw new IllegalArgumentException("A exceção de validação exige ao menos uma violação.");
    }
    this.violacoes = List.copyOf(violacoes);
  }

  public List<ViolacaoRegra> getViolacoes() {
    return violacoes;
  }

  /** Mensagens agregadas por nome do campo, mantendo a ordem das violações. */
  public Map<String, List<String>> mensagensPorCampo() {
    Map<String, List<String>> porCampo = new LinkedHashMap<>();
    for (ViolacaoRegra v : violacoes) {
      porCampo.computeIfAbsent(v.campo(), k -> new ArrayList<>()).add(v.mensagem());
    }
    return porCampo;
  }

  private static String construirMensagem(List<ViolacaoRegra> violacoes) {
    if (violacoes == null || violacoes.isEmpty()) {
      return "A despesa não passou na validação.";
    }
    return violacoes.get(0).mensagem();
  }
}
