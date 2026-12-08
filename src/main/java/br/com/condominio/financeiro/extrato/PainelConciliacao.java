package br.com.condominio.financeiro.extrato;

import br.com.condominio.financeiro.cadastro.conta.Conta;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.entrada.Entrada;
import br.com.condominio.financeiro.entrada.TransferenciaInterna;
import java.util.List;
import java.util.Set;

/** Dados consolidados exibidos na tela de conciliação bancária (FIN-052, FIN-054). */
public record PainelConciliacao(
    List<Conta> contas,
    Long contaSelecionadaId,
    ImportacaoExtrato ultimaImportacao,
    List<LancamentoExtrato> pendentes,
    List<LancamentoExtrato> semLancamento,
    List<ItemAmbiguo> ambiguos,
    List<LancamentoExtrato> conciliados,
    List<LancamentoExtrato> ignorados,
    List<Despesa> despesasDisponiveis,
    List<Entrada> entradasDisponiveis,
    List<TransferenciaInterna> transferenciasDisponiveis,
    Set<Long> lancamentosTarifaIds) {}
