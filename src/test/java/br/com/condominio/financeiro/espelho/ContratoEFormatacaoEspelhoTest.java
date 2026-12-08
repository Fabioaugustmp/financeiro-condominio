package br.com.condominio.financeiro.espelho;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.categoria.GrupoCategoria;
import br.com.condominio.financeiro.cadastro.fornecedor.Fornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorDados;
import br.com.condominio.financeiro.cadastro.fornecedor.SituacaoFornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.TipoFornecedor;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaDados;
import br.com.condominio.financeiro.despesa.FormaPagamento;
import br.com.condominio.financeiro.despesa.OrigemRecurso;
import br.com.condominio.financeiro.despesa.StatusDespesa;
import br.com.condominio.financeiro.despesa.TipoGasto;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * Testes da FIN-082: conferência do contrato de colunas contra o arquivo real {@code
 * dados/planilha_espelho_FinRPP_modelo.txt}, bloqueio por cabeçalho alterado ou localidade
 * diferente de {@code pt_BR}, e formatação exata de dinheiro, datas, parcelas, NF e maiúsculas.
 */
class ContratoEFormatacaoEspelhoTest {

  private final FormatadorEspelho formatador = new FormatadorEspelho();

  @Test
  void contratoBateExatamenteComOsCabecalhosDoArquivoModeloFinRpp() throws IOException {
    Path modelo = Path.of("dados", "planilha_espelho_FinRPP_modelo.txt");
    assumeTrue(Files.exists(modelo), "dados/planilha_espelho_FinRPP_modelo.txt não está no disco.");

    Map<String, List<String>> cabecalhosDoModelo = extrairCabecalhosDoModelo(modelo);
    for (AbaPlanilha aba : AbaPlanilha.values()) {
      List<String> lido = cabecalhosDoModelo.get(aba.nome());
      assertThat(lido)
          .as("Cabeçalhos da aba %s no modelo", aba.nome())
          .isNotNull()
          .hasSize(aba.quantidadeColunas())
          .containsExactlyElementsOf(ContratoPlanilha.cabecalhos(aba));
    }

    // VerificadorPlanilha aprova quando a planilha responde com os cabeçalhos do modelo e pt_BR.
    EspelhoProperties props = new EspelhoProperties();
    props.setSheetsBaseUrl("https://sheets.teste");
    RestClient.Builder builder = RestClient.builder();
    MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();

    configurarPlanilhaValida(servidor, "plan-modelo", "pt_BR", cabecalhosDoModelo);

    VerificadorPlanilha verificador =
        new VerificadorPlanilha(new ClienteSheets(builder, props, () -> "token"));
    VerificadorPlanilha.ResultadoVerificacao resultado = verificador.exigirValida("plan-modelo");
    servidor.verify();

    assertThat(resultado.valido()).isTrue();
    assertThat(resultado.problemas()).isEmpty();
    assertThat(resultado.sheetId(AbaPlanilha.DESPESAS)).isEqualTo(10);
    assertThat(resultado.sheetId(AbaPlanilha.ENTRADAS)).isEqualTo(20);
    assertThat(resultado.sheetId(AbaPlanilha.FUNDO_RESERVA)).isEqualTo(30);
  }

  @Test
  void verificadorBloqueiaQuandoCabecalhoEhAlteradoOuLocalidadeNaoEhPtBr() {
    EspelhoProperties props = new EspelhoProperties();
    props.setSheetsBaseUrl("https://sheets.teste");
    RestClient.Builder builder = RestClient.builder();
    MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();

    Map<String, List<String>> cabecalhosAlterados = new LinkedHashMap<>();
    List<String> despesasAlterado = new ArrayList<>(ContratoPlanilha.CABECALHOS_DESPESAS);
    despesasAlterado.set(3, "Valor Líquido Alterado");
    cabecalhosAlterados.put(AbaPlanilha.DESPESAS.nome(), despesasAlterado);
    cabecalhosAlterados.put(AbaPlanilha.ENTRADAS.nome(), ContratoPlanilha.CABECALHOS_ENTRADAS);
    cabecalhosAlterados.put(
        AbaPlanilha.FUNDO_RESERVA.nome(), ContratoPlanilha.CABECALHOS_FUNDO_RESERVA);

    configurarPlanilhaValida(servidor, "plan-alterada", "en_US", cabecalhosAlterados);

    VerificadorPlanilha verificador =
        new VerificadorPlanilha(new ClienteSheets(builder, props, () -> "token"));
    assertThatThrownBy(() -> verificador.exigirValida("plan-alterada"))
        .isInstanceOf(ContratoPlanilhaInvalidoException.class)
        .hasMessageContaining("en_US")
        .hasMessageContaining("pt_BR")
        .hasMessageContaining("coluna D")
        .hasMessageContaining("Valor Liquido");
    servidor.verify();
  }

  @Test
  void formatadorPreservaParcelasNfEChaveDe44DigitosComoTextoEEnviaDinheiroComoNumeroJson() {
    assertThat(formatador.parcelas(2, 6)).isEqualTo("'02/06");
    assertThat(formatador.numeroNotaFiscal("6.181")).isEqualTo("'6.181");
    assertThat(formatador.numeroNotaFiscal("175/21651879-6")).isEqualTo("'175/21651879-6");
    String chave44 = "52250422100536000111651060001852141251384018";
    assertThat(chave44).hasSize(44);
    assertThat(formatador.numeroNotaFiscal(chave44)).isEqualTo("'" + chave44);
    assertThat(formatador.numeroNotaFiscal("  ")).isEmpty();
    assertThat(formatador.dinheiro(new BigDecimal("2627.47"))).isEqualByComparingTo("2627.47");
    assertThat(formatador.mesCompetencia(LocalDate.of(2026, 10, 1))).isEqualTo("Outubro");

    Categoria cat = Categoria.nova("Manutenção", GrupoCategoria.MANUTENCAO, false);
    Fornecedor forn =
        Fornecedor.novo(
            new FornecedorDados(
                "Elevadores Otis Ltda",
                null,
                TipoFornecedor.PJ,
                null,
                null,
                SituacaoFornecedor.ATIVO),
            cat,
            SituacaoFornecedor.ATIVO);
    DespesaDados dados =
        new DespesaDados(
            1L,
            1L,
            null,
            "Manutenção mensal elevadores",
            LocalDate.of(2026, 10, 1),
            "6.181",
            LocalDate.of(2026, 10, 3),
            2,
            6,
            LocalDate.of(2026, 10, 15),
            LocalDate.of(2026, 10, 14),
            FormaPagamento.DEBITO_AUTOMATICO,
            null,
            OrigemRecurso.PREVISAO_ORCAMENTARIA,
            new BigDecimal("2627.47"),
            new BigDecimal("100.00"),
            new BigDecimal("50.00"),
            TipoGasto.FIXO,
            null,
            List.of());
    Despesa despesa =
        Despesa.nova(
            "D0601",
            LocalDate.of(2026, 10, 10),
            null,
            forn,
            cat,
            null,
            null,
            dados,
            new BigDecimal("2777.47"),
            StatusDespesa.PAGA);

    // 17:30 UTC == 14:30 America/Sao_Paulo (-03:00).
    OffsetDateTime momentoUtc = OffsetDateTime.of(2026, 10, 14, 17, 30, 5, 0, ZoneOffset.UTC);
    List<Object> linha =
        formatador.linhaDespesa(
            despesa,
            momentoUtc,
            List.of(
                "https://drive.google.com/file/d/1/view",
                "https://drive.google.com/file/d/2/view"));

    assertThat(linha)
        .containsExactly(
            "14/10/2026 14:30:05",
            "ELEVADORES OTIS LTDA",
            "MANUTENÇÃO MENSAL ELEVADORES",
            new BigDecimal("2627.47"),
            "'02/06",
            "14/10/2026",
            "Débito Automático",
            "Previsão Orçamentária (Demonstrativo do Mês)",
            "'6.181",
            "03/10/2026",
            new BigDecimal("100.00"),
            new BigDecimal("50.00"),
            new BigDecimal("2777.47"),
            "Outubro",
            "Fixo",
            "https://drive.google.com/file/d/1/view, https://drive.google.com/file/d/2/view");

    // Confirma que ClienteSheets serializa 2627.47 como número JSON (sem aspas) e '02/06/'6.181
    // como texto.
    EspelhoProperties props = new EspelhoProperties();
    props.setSheetsBaseUrl("https://sheets.teste");
    RestClient.Builder builder = RestClient.builder();
    MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
    AtomicReference<String> jsonEnviado = new AtomicReference<>();

    servidor
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/plan-1/values/Despesas%21A898%3AP898?valueInputOption=USER_ENTERED"))
        .andExpect(method(HttpMethod.PUT))
        .andExpect(req -> jsonEnviado.set(req.getBody().toString()))
        .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

    ClienteSheets sheets = new ClienteSheets(builder, props, () -> "token");
    sheets.atualizarIntervalo("plan-1", AbaPlanilha.DESPESAS.intervaloLinha(898), List.of(linha));
    servidor.verify();

    assertThat(jsonEnviado.get())
        .contains(",2627.47,")
        .contains(",2777.47,")
        .contains("\"'02/06\"")
        .contains("\"'6.181\"")
        .doesNotContain("R$");
  }

  @Test
  void formatadorMontaLinhasDeEntradasEFundoDeReservaComLarguraExata() {
    OffsetDateTime momento = OffsetDateTime.of(2026, 10, 14, 15, 0, 0, 0, ZoneOffset.ofHours(-3));

    List<Object> entrada =
        formatador.linhaEntrada(
            momento,
            "Assiscon Garantidora",
            new BigDecimal("15000.50"),
            LocalDate.of(2026, 10, 5),
            "Repasse mensal outubro",
            "Pix",
            "Garantidora de Crédito",
            List.of("https://drive.google.com/file/d/e1/view"),
            LocalDate.of(2026, 10, 1));
    assertThat(entrada).hasSize(9);
    assertThat(entrada.get(1)).isEqualTo("ASSISCON GARANTIDORA");
    assertThat(entrada.get(2)).isEqualTo(new BigDecimal("15000.50"));
    assertThat(entrada.get(8)).isEqualTo("Outubro");

    List<Object> fundo =
        formatador.linhaFundoReserva(
            momento,
            "Aplicação",
            "Fundo de Reserva (10%)",
            LocalDate.of(2026, 10, 8),
            new BigDecimal("9800.00"),
            new BigDecimal("12.50"),
            "Aplicação mensal fundo",
            List.of(),
            LocalDate.of(2026, 10, 1));
    assertThat(fundo).hasSize(10);
    assertThat(fundo.get(4)).isEqualTo(new BigDecimal("9800.00"));
    assertThat(fundo.get(5)).isEqualTo(new BigDecimal("12.50"));
    assertThat(fundo.get(6)).isEqualTo(new BigDecimal("9812.50"));
    assertThat(fundo.get(7)).isEqualTo("APLICAÇÃO MENSAL FUNDO");
    assertThat(fundo.get(9)).isEqualTo("Outubro");
  }

  private static Map<String, List<String>> extrairCabecalhosDoModelo(Path modelo)
      throws IOException {
    List<String> linhas = Files.readAllLines(modelo, StandardCharsets.UTF_8);
    Map<String, List<String>> mapa = new LinkedHashMap<>();
    for (int i = 0; i < linhas.size() - 1; i++) {
      String linha = linhas.get(i);
      if (linha.startsWith("## Sheet name: ")) {
        String aba = linha.substring("## Sheet name: ".length()).trim();
        String linhaCabecalho = linhas.get(i + 1);
        mapa.put(aba, List.of(linhaCabecalho.split(",", -1)));
      }
    }
    return mapa;
  }

  private static void configurarPlanilhaValida(
      MockRestServiceServer servidor,
      String planilhaId,
      String locale,
      Map<String, List<String>> cabecalhos) {
    servidor
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + planilhaId
                    + "?fields=properties(title,locale),sheets(properties(sheetId,title))"))
        .andExpect(method(HttpMethod.GET))
        .andRespond(
            withSuccess(
                """
                {
                  "properties": {"title": "FinRPP - Cópia", "locale": "%s"},
                  "sheets": [
                    {"properties": {"sheetId": 10, "title": "Despesas"}},
                    {"properties": {"sheetId": 20, "title": "Entradas"}},
                    {"properties": {"sheetId": 30, "title": "Fundo de Reserva/Poupança"}}
                  ]
                }
                """
                    .formatted(locale),
                MediaType.APPLICATION_JSON));

    servidor
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + planilhaId
                    + "/values/Despesas%21A1%3AP1?valueRenderOption=UNFORMATTED_VALUE&dateTimeRenderOption=FORMATTED_STRING"))
        .andExpect(method(HttpMethod.GET))
        .andRespond(
            withSuccess(
                jsonValores(cabecalhos.get(AbaPlanilha.DESPESAS.nome())),
                MediaType.APPLICATION_JSON));

    servidor
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + planilhaId
                    + "/values/Entradas%21A1%3AI1?valueRenderOption=UNFORMATTED_VALUE&dateTimeRenderOption=FORMATTED_STRING"))
        .andExpect(method(HttpMethod.GET))
        .andRespond(
            withSuccess(
                jsonValores(cabecalhos.get(AbaPlanilha.ENTRADAS.nome())),
                MediaType.APPLICATION_JSON));

    servidor
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + planilhaId
                    + "/values/Fundo%20de%20Reserva%2FPoupan%C3%A7a%21A1%3AJ1?valueRenderOption=UNFORMATTED_VALUE&dateTimeRenderOption=FORMATTED_STRING"))
        .andExpect(method(HttpMethod.GET))
        .andRespond(
            withSuccess(
                jsonValores(cabecalhos.get(AbaPlanilha.FUNDO_RESERVA.nome())),
                MediaType.APPLICATION_JSON));
  }

  private static String jsonValores(List<String> cabecalhos) {
    StringBuilder sb = new StringBuilder("{\"values\":[[");
    for (int i = 0; i < cabecalhos.size(); i++) {
      if (i > 0) {
        sb.append(',');
      }
      sb.append('"').append(cabecalhos.get(i).replace("\"", "\\\"")).append('"');
    }
    sb.append("]]}");
    return sb.toString();
  }
}
