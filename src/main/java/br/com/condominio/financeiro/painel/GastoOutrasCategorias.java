package br.com.condominio.financeiro.painel;

import java.math.BigDecimal;

/** Linha "Outras categorias somam" do painel Início (FIN-092). */
public record GastoOutrasCategorias(int quantidade, BigDecimal valor, BigDecimal percentual) {}
