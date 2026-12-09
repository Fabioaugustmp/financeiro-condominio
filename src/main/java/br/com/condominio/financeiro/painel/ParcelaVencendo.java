package br.com.condominio.financeiro.painel;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Item da seção "Parcelas vencendo em 30 dias" na tela Início (FIN-062). */
public record ParcelaVencendo(
    String fornecedorNome,
    String contratoOuDescricao,
    String parcelaTexto,
    LocalDate vencimento,
    BigDecimal valor,
    String link,
    boolean projetada) {}
