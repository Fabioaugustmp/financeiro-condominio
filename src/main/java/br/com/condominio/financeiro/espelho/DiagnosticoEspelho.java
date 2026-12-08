package br.com.condominio.financeiro.espelho;

import java.util.ArrayList;
import java.util.List;

/**
 * Diagnóstico de conexão com a planilha configurada em {@code espelho.planilha.id} (FIN-081). Lê
 * somente leitura o título, a localidade e os cabeçalhos das três abas de dados.
 */
public class DiagnosticoEspelho {

  private final ClienteSheets sheets;
  private final EspelhoProperties props;

  public DiagnosticoEspelho(ClienteSheets sheets, EspelhoProperties props) {
    this.sheets = sheets;
    this.props = props;
  }

  public ResultadoDiagnostico executar() {
    String planilhaId = props.getPlanilha().getId();
    MetadadosPlanilha meta = sheets.lerMetadados(planilhaId);
    List<AbaDiagnostico> abas = new ArrayList<>();
    for (AbaPlanilha aba : AbaPlanilha.values()) {
      List<String> cabecalhos = sheets.lerCabecalho(planilhaId, aba.nome(), aba.colunaFinal());
      abas.add(new AbaDiagnostico(aba.nome(), aba.colunaFinal(), cabecalhos));
    }
    return new ResultadoDiagnostico(meta.titulo(), meta.locale(), abas);
  }

  public record AbaDiagnostico(String nome, String colunaFinal, List<String> cabecalhos) {}

  public record ResultadoDiagnostico(String titulo, String locale, List<AbaDiagnostico> abas) {}
}
