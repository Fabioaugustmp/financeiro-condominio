package br.com.condominio.financeiro.despesa;

import java.time.OffsetDateTime;
import java.util.List;

/** Evento unificado na linha do tempo da ficha de uma despesa (FIN-060). */
public record EventoHistoricoDespesa(
    OffsetDateTime momento,
    String tipo,
    String autor,
    String resumo,
    List<MudancaCampo> mudancas) {}
