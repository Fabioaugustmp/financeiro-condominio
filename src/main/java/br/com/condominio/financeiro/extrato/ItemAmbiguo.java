package br.com.condominio.financeiro.extrato;

import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.entrada.Entrada;
import java.util.List;

/** Lançamento ambíguo do extrato acompanhado das candidatas encontradas (FIN-052). */
public record ItemAmbiguo(
    LancamentoExtrato lancamento,
    List<Despesa> despesasCandidatas,
    List<Entrada> entradasCandidatas) {}
