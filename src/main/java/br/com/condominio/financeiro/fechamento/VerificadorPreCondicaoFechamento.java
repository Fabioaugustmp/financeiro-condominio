package br.com.condominio.financeiro.fechamento;

import java.time.YearMonth;

/**
 * Ponto de extensão para pré-condições adicionais do fechamento mensal (ex.: conferência do espelho
 * na planilha no FIN-088).
 */
public interface VerificadorPreCondicaoFechamento {

  ItemChecklistFechamento avaliar(YearMonth mes);
}
