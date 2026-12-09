package br.com.condominio.financeiro.espelho;

import java.time.OffsetDateTime;
import java.util.List;

/** Resultado da conferência entre a planilha Google FinRPP e o sistema (FIN-088). */
public record ResultadoConferenciaEspelho(
    OffsetDateTime executadaEm,
    boolean modoAtivo,
    List<DivergenciaEspelho> divergencias,
    List<LinhaSemFinId> linhasSemFinId,
    List<EspelhoEvento> eventosComProblema,
    List<String> problemasContrato) {

  public boolean semProblemas() {
    return divergencias.isEmpty()
        && linhasSemFinId.isEmpty()
        && eventosComProblema.isEmpty()
        && problemasContrato.isEmpty();
  }

  public record DivergenciaEspelho(
      AbaPlanilha aba, int linhaPlanilha, String finId, List<String> diferencas) {}

  public record LinhaSemFinId(AbaPlanilha aba, int linhaPlanilha, String carimbo, String resumo) {}
}
