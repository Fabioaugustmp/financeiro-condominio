package br.com.condominio.financeiro.espelho;

import java.util.List;

/** Dados exibidos na tela do espelho na planilha FinRPP (FIN-089). */
public record PainelEspelho(
    ModoEspelho modo,
    String planilhaId,
    String urlPlanilha,
    long enviadosHoje,
    long naFila,
    long comErro,
    List<EspelhoEvento> fila,
    ResultadoConferenciaEspelho ultimaConferencia) {}
