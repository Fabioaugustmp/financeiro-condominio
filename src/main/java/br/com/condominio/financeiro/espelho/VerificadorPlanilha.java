package br.com.condominio.financeiro.espelho;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Confere localidade {@code pt_BR}, existência das três abas e igualdade exata da linha 1 de
 * cabeçalhos com {@link ContratoPlanilha} antes de qualquer escrita (FIN-082).
 */
public class VerificadorPlanilha {

  private final ClienteSheets sheets;

  public VerificadorPlanilha(ClienteSheets sheets) {
    this.sheets = sheets;
  }

  public ResultadoVerificacao verificar(String spreadsheetId) {
    MetadadosPlanilha meta = sheets.lerMetadados(spreadsheetId);
    List<String> problemas = new ArrayList<>();
    Map<AbaPlanilha, Integer> sheetIds = new EnumMap<>(AbaPlanilha.class);

    if (!ContratoPlanilha.LOCALE_EXIGIDO.equals(meta.locale())) {
      problemas.add(
          "Localidade da planilha é '"
              + meta.locale()
              + "', esperado '"
              + ContratoPlanilha.LOCALE_EXIGIDO
              + "'.");
    }

    for (AbaPlanilha aba : AbaPlanilha.values()) {
      Optional<MetadadosPlanilha.AbaMetadados> encontrada = meta.abaPorNome(aba.nome());
      if (encontrada.isEmpty()) {
        problemas.add("Aba '" + aba.nome() + "' não encontrada na planilha.");
        continue;
      }
      sheetIds.put(aba, encontrada.get().sheetId());
      List<String> atual = sheets.lerCabecalho(spreadsheetId, aba.nome(), aba.colunaFinal());
      List<String> esperado = ContratoPlanilha.cabecalhos(aba);
      if (!esperado.equals(atual)) {
        problemas.add(descreverDiferenca(aba, esperado, atual));
      }
    }

    return new ResultadoVerificacao(problemas.isEmpty(), sheetIds, List.copyOf(problemas));
  }

  public ResultadoVerificacao exigirValida(String spreadsheetId) {
    ResultadoVerificacao resultado = verificar(spreadsheetId);
    if (!resultado.valido()) {
      throw new ContratoPlanilhaInvalidoException(resultado.problemas());
    }
    return resultado;
  }

  private static String descreverDiferenca(
      AbaPlanilha aba, List<String> esperado, List<String> atual) {
    if (atual.size() != esperado.size()) {
      return "Cabeçalho da aba '"
          + aba.nome()
          + "' tem "
          + atual.size()
          + " coluna(s), esperado "
          + esperado.size()
          + ".";
    }
    for (int i = 0; i < esperado.size(); i++) {
      if (!esperado.get(i).equals(atual.get(i))) {
        char coluna = (char) ('A' + i);
        return "Cabeçalho da aba '"
            + aba.nome()
            + "' na coluna "
            + coluna
            + " é '"
            + atual.get(i)
            + "', esperado '"
            + esperado.get(i)
            + "'.";
      }
    }
    return "Cabeçalho da aba '" + aba.nome() + "' diverge do contrato.";
  }

  public record ResultadoVerificacao(
      boolean valido, Map<AbaPlanilha, Integer> sheetIds, List<String> problemas) {

    public int sheetId(AbaPlanilha aba) {
      Integer id = sheetIds.get(aba);
      if (id == null) {
        throw new ErroEspelhoException("SheetId não encontrado para a aba " + aba.nome() + ".");
      }
      return id;
    }
  }
}
