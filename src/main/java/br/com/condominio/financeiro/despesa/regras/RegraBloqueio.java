package br.com.condominio.financeiro.despesa.regras;

import java.util.List;

/**
 * Regra de bloqueio (B01–B11, ESPECIFICACAO seção 3). Avalia os dados de uma despesa antes de
 * salvar e devolve as violações por campo, sem gravar no banco.
 */
public interface RegraBloqueio {

  /** Código da regra, por exemplo {@code B01}. */
  String codigo();

  /** Devolve as violações encontradas (lista vazia se a despesa atende à regra). */
  List<ViolacaoRegra> avaliar(ContextoDespesa contexto);
}
