package br.com.condominio.financeiro.painel;

import java.math.BigDecimal;

/** Item da seção "Gasto por categoria" da tela Início (FIN-062). */
public record GastoCategoria(
    Long categoriaId,
    String categoriaNome,
    BigDecimal valor,
    BigDecimal percentual,
    BigDecimal larguraBarra) {}
