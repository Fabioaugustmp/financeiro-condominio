package br.com.condominio.financeiro.espelho;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

/**
 * Cliente REST fino para Google Sheets API v4 usando {@link RestClient} do Spring (FIN-081). Não
 * usa clientes Java gerados do Google e nunca chama {@code values.append}, {@code deleteDimension}
 * nem {@code insertDimension} (ESPELHO_PLANILHA, seção 1).
 */
public class ClienteSheets {

  public static final String CHAVE_FIN_ID = "fin_id";

  private final RestClient http;
  private final ProvedorTokenGoogle tokens;

  public ClienteSheets(
      RestClient.Builder builder, EspelhoProperties props, ProvedorTokenGoogle tokens) {
    this.http = builder.baseUrl(props.getSheetsBaseUrl()).build();
    this.tokens = tokens;
  }

  public MetadadosPlanilha lerMetadados(String spreadsheetId) {
    exigirPlanilhaId(spreadsheetId);
    RespostaPlanilha resposta =
        http.get()
            .uri(
                "/v4/spreadsheets/{id}?fields=properties(title,locale),sheets(properties(sheetId,title))",
                spreadsheetId)
            .header(HttpHeaders.AUTHORIZATION, bearer())
            .retrieve()
            .body(RespostaPlanilha.class);
    if (resposta == null || resposta.properties() == null) {
      throw new ErroEspelhoException("Google Sheets não retornou metadados da planilha.");
    }
    List<MetadadosPlanilha.AbaMetadados> abas =
        resposta.sheets() == null
            ? List.of()
            : resposta.sheets().stream()
                .filter(s -> s.properties() != null)
                .map(s ->
                    new MetadadosPlanilha.AbaMetadados(
                        s.properties().sheetId(), s.properties().title()))
                .toList();
    return new MetadadosPlanilha(
        resposta.properties().title(), resposta.properties().locale(), abas);
  }

  public List<List<Object>> lerValores(String spreadsheetId, String intervalo) {
    exigirPlanilhaId(spreadsheetId);
    RespostaValores resposta =
        http.get()
            .uri(
                "/v4/spreadsheets/{id}/values/{range}?valueRenderOption=UNFORMATTED_VALUE&dateTimeRenderOption=FORMATTED_STRING",
                spreadsheetId,
                intervalo)
            .header(HttpHeaders.AUTHORIZATION, bearer())
            .retrieve()
            .body(RespostaValores.class);
    if (resposta == null || resposta.values() == null) {
      return List.of();
    }
    return resposta.values();
  }

  public List<String> lerCabecalho(String spreadsheetId, String nomeAba, String colunaFinal) {
    List<List<Object>> linhas = lerValores(spreadsheetId, nomeAba + "!A1:" + colunaFinal + "1");
    if (linhas.isEmpty()) {
      return List.of();
    }
    List<String> cabecalhos = new ArrayList<>();
    for (Object celula : linhas.get(0)) {
      cabecalhos.add(celula == null ? "" : celula.toString());
    }
    return cabecalhos;
  }

  /** Grava valores num intervalo exato via {@code values.update} com {@code USER_ENTERED}. */
  public void atualizarIntervalo(
      String spreadsheetId, String intervalo, List<List<Object>> valores) {
    exigirPlanilhaId(spreadsheetId);
    Map<String, Object> corpo =
        Map.of("range", intervalo, "majorDimension", "ROWS", "values", valores);
    http.put()
        .uri(
            "/v4/spreadsheets/{id}/values/{range}?valueInputOption=USER_ENTERED",
            spreadsheetId,
            intervalo)
        .header(HttpHeaders.AUTHORIZATION, bearer())
        .contentType(MediaType.APPLICATION_JSON)
        .body(corpo)
        .retrieve()
        .toBodilessEntity();
  }

  /**
   * Procura uma linha marcada com developer metadata {@code fin_id=<valor>} na aba indicada.
   * Devolve o número da linha na planilha (base 1).
   */
  public Optional<Integer> buscarLinhaPorFinId(String spreadsheetId, int sheetId, String finId) {
    exigirPlanilhaId(spreadsheetId);
    Map<String, Object> filtro =
        Map.of(
            "developerMetadataLookup",
            Map.of(
                "metadataKey",
                CHAVE_FIN_ID,
                "metadataValue",
                finId,
                "locationType",
                "ROW",
                "visibility",
                "DOCUMENT"));
    Map<String, Object> corpo = Map.of("dataFilters", List.of(filtro));
    RespostaBuscaMetadata resposta =
        http.post()
            .uri("/v4/spreadsheets/{id}/developerMetadata:search", spreadsheetId)
            .header(HttpHeaders.AUTHORIZATION, bearer())
            .contentType(MediaType.APPLICATION_JSON)
            .body(corpo)
            .retrieve()
            .body(RespostaBuscaMetadata.class);
    if (resposta == null || resposta.matchedDeveloperMetadata() == null) {
      return Optional.empty();
    }
    for (MetadataEncontrado item : resposta.matchedDeveloperMetadata()) {
      if (item.developerMetadata() == null || item.developerMetadata().location() == null) {
        continue;
      }
      DimensaoLinha dim = item.developerMetadata().location().dimensionRange();
      if (dim != null
          && dim.sheetId() == sheetId
          && "ROWS".equals(dim.dimension())
          && dim.startIndex() != null) {
        return Optional.of(dim.startIndex() + 1);
      }
    }
    return Optional.empty();
  }

  /**
   * Lista todas as linhas (base 1) marcadas com developer metadata {@code fin_id} em uma aba
   * específica (usado na conferência semanal e sob demanda, FIN-088).
   */
  public Map<Integer, String> listarFinIdsNaAba(String spreadsheetId, int sheetId) {
    exigirPlanilhaId(spreadsheetId);
    Map<String, Object> filtro =
        Map.of(
            "developerMetadataLookup",
            Map.of("metadataKey", CHAVE_FIN_ID, "locationType", "ROW", "visibility", "DOCUMENT"));
    Map<String, Object> corpo = Map.of("dataFilters", List.of(filtro));
    RespostaBuscaMetadata resposta =
        http.post()
            .uri("/v4/spreadsheets/{id}/developerMetadata:search", spreadsheetId)
            .header(HttpHeaders.AUTHORIZATION, bearer())
            .contentType(MediaType.APPLICATION_JSON)
            .body(corpo)
            .retrieve()
            .body(RespostaBuscaMetadata.class);
    Map<Integer, String> mapa = new LinkedHashMap<>();
    if (resposta == null || resposta.matchedDeveloperMetadata() == null) {
      return mapa;
    }
    for (MetadataEncontrado item : resposta.matchedDeveloperMetadata()) {
      if (item.developerMetadata() == null || item.developerMetadata().location() == null) {
        continue;
      }
      DimensaoLinha dim = item.developerMetadata().location().dimensionRange();
      if (dim != null
          && dim.sheetId() == sheetId
          && "ROWS".equals(dim.dimension())
          && dim.startIndex() != null
          && item.developerMetadata().metadataValue() != null) {
        mapa.put(dim.startIndex() + 1, item.developerMetadata().metadataValue());
      }
    }
    return mapa;
  }

  /** Associa developer metadata {@code fin_id=<valor>} a uma linha (base 1) via batchUpdate. */
  public void gravarFinIdNaLinha(String spreadsheetId, int sheetId, int linha1Based, String finId) {
    exigirPlanilhaId(spreadsheetId);
    Map<String, Object> metadata =
        Map.of(
            "metadataKey",
            CHAVE_FIN_ID,
            "metadataValue",
            finId,
            "visibility",
            "DOCUMENT",
            "location",
            Map.of(
                "dimensionRange",
                Map.of(
                    "sheetId",
                    sheetId,
                    "dimension",
                    "ROWS",
                    "startIndex",
                    linha1Based - 1,
                    "endIndex",
                    linha1Based)));
    Map<String, Object> corpo =
        Map.of(
            "requests",
            List.of(Map.of("createDeveloperMetadata", Map.of("developerMetadata", metadata))));
    http.post()
        .uri("/v4/spreadsheets/{id}:batchUpdate", spreadsheetId)
        .header(HttpHeaders.AUTHORIZATION, bearer())
        .contentType(MediaType.APPLICATION_JSON)
        .body(corpo)
        .retrieve()
        .toBodilessEntity();
  }

  private String bearer() {
    return "Bearer " + tokens.obterAccessToken();
  }

  private static void exigirPlanilhaId(String spreadsheetId) {
    if (spreadsheetId == null || spreadsheetId.isBlank()) {
      throw new ErroEspelhoException("Configure ESPELHO_PLANILHA_ID com o ID da planilha.");
    }
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record RespostaPlanilha(PropriedadesPlanilha properties, List<AbaPlanilhaDto> sheets) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record PropriedadesPlanilha(String title, String locale) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record AbaPlanilhaDto(PropriedadesAba properties) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record PropriedadesAba(int sheetId, String title) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record RespostaValores(String range, List<List<Object>> values) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record RespostaBuscaMetadata(List<MetadataEncontrado> matchedDeveloperMetadata) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record MetadataEncontrado(DeveloperMetadataDto developerMetadata) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record DeveloperMetadataDto(String metadataKey, String metadataValue, LocalizacaoDto location) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record LocalizacaoDto(DimensaoLinha dimensionRange) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record DimensaoLinha(int sheetId, String dimension, Integer startIndex, Integer endIndex) {}
}
