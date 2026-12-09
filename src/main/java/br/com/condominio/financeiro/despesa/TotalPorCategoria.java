package br.com.condominio.financeiro.despesa;

import java.math.BigDecimal;

/** Projeção para agregação de despesas pagas por categoria (FIN-062, FIN-063, FIN-067). */
public interface TotalPorCategoria {

  Long getCategoriaId();

  String getCategoriaNome();

  BigDecimal getTotal();
}
