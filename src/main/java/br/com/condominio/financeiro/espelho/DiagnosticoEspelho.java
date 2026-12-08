package br.com.condominio.financeiro.espelho;

import java.util.ArrayList;
import java.util.List;

/**
 * Diagnóstico de conexão com a planilha configurada em {@code espelho.planilha.id} (FIN-081). Lê
 * somente leitura o título, a localidade e os cabeçalhos das três abas de dados.
 */
public class DiagnosticoEspelho {

  public static final List<AbaAlvo> ABAS_PADRAO =
      List.of(
          new AbaAlvo("Despesas", "P"),
          new AbaAlvo("Entradas", "I"),
          new AbaAlvo("Fundo de Reserva/Poupança", "J"));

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
    for (AbaAlvo alvo : ABAS_PADRAO) {
      List<String> cabecalhos = sheets.lerCabecalho(planilhaId, alvo.nome(), alvo.colunaFinal());
      abas.add(new AbaDiagnostico(alvo.nome(), alvo.colunaFinal(), cabecalhos));
    }
    return new ResultadoDiagnostico(meta.titulo(), meta.locale(), abas);
  }

  public record AbaAlvo(String nome, String colunaFinal) {}

  public record AbaDiagnostico(String nome, String colunaFinal, List<String> cabecalhos) {}

  public record ResultadoDiagnostico(String titulo, String locale, List<AbaDiagnostico> abas) {}
}
