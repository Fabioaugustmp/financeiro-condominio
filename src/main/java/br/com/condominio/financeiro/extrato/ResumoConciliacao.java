package br.com.condominio.financeiro.extrato;

import java.util.List;

/** Resultado de uma execução da conciliação automática (FIN-051). */
public record ResumoConciliacao(
    int conciliados,
    int ambiguos,
    int semCorrespondente,
    List<LancamentoExtrato> semCorrespondenteLista) {}
