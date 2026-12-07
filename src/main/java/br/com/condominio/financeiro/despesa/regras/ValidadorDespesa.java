package br.com.condominio.financeiro.despesa.regras;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Executa todas as regras de bloqueio (B01–B11) registradas como beans e agrega todas as violações
 * encontradas por campo, sem parar no primeiro erro.
 */
@Component
public class ValidadorDespesa {

  private final List<RegraBloqueio> regras;

  public ValidadorDespesa(List<RegraBloqueio> regras) {
    this.regras = List.copyOf(regras);
  }

  /** Avalia todas as regras em sequência e devolve todas as violações encontradas. */
  public List<ViolacaoRegra> avaliar(ContextoDespesa contexto) {
    List<ViolacaoRegra> violacoes = new ArrayList<>();
    for (RegraBloqueio regra : regras) {
      violacoes.addAll(regra.avaliar(contexto));
    }
    return List.copyOf(violacoes);
  }

  /** Avalia todas as regras e agrupa as mensagens por campo. */
  public Map<String, List<String>> avaliarPorCampo(ContextoDespesa contexto) {
    Map<String, List<String>> porCampo = new LinkedHashMap<>();
    for (ViolacaoRegra violacao : avaliar(contexto)) {
      porCampo.computeIfAbsent(violacao.campo(), k -> new ArrayList<>()).add(violacao.mensagem());
    }
    return porCampo;
  }

  /** Lança {@link ValidacaoDespesaException} se qualquer regra de bloqueio falhar. */
  public void validar(ContextoDespesa contexto) {
    List<ViolacaoRegra> violacoes = avaliar(contexto);
    if (!violacoes.isEmpty()) {
      throw new ValidacaoDespesaException(violacoes);
    }
  }
}
