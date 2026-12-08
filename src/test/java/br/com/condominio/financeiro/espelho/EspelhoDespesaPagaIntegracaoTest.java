package br.com.condominio.financeiro.espelho;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import br.com.condominio.financeiro.RelogioFixoTestConfig;
import br.com.condominio.financeiro.alerta.AlertaService;
import br.com.condominio.financeiro.aprovacao.AprovacaoService;
import br.com.condominio.financeiro.armazenamento.ArmazenamentoArquivos;
import br.com.condominio.financeiro.armazenamento.ArquivoEnviado;
import br.com.condominio.financeiro.cadastro.alcada.Alcada;
import br.com.condominio.financeiro.cadastro.alcada.AlcadaRepository;
import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.categoria.CategoriaRepository;
import br.com.condominio.financeiro.cadastro.categoria.GrupoCategoria;
import br.com.condominio.financeiro.cadastro.conta.Conta;
import br.com.condominio.financeiro.cadastro.conta.ContaDados;
import br.com.condominio.financeiro.cadastro.conta.ContaRepository;
import br.com.condominio.financeiro.cadastro.conta.TipoConta;
import br.com.condominio.financeiro.cadastro.fornecedor.Fornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorDados;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorRepository;
import br.com.condominio.financeiro.cadastro.fornecedor.SituacaoFornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.TipoFornecedor;
import br.com.condominio.financeiro.despesa.AnexoComprovante;
import br.com.condominio.financeiro.despesa.Comprovante;
import br.com.condominio.financeiro.despesa.ComprovanteRepository;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaDados;
import br.com.condominio.financeiro.despesa.DespesaRepository;
import br.com.condominio.financeiro.despesa.DespesaService;
import br.com.condominio.financeiro.despesa.FormaPagamento;
import br.com.condominio.financeiro.despesa.OrigemRecurso;
import br.com.condominio.financeiro.despesa.TipoComprovante;
import br.com.condominio.financeiro.despesa.TipoGasto;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixo;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixoConfig;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.client.RestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Testes de integração da FIN-084: pagar despesa gera evento {@code CRIAR} na aba Despesas, envia
 * comprovantes ao Drive preenchendo a coluna P, escreve exatamente na próxima linha vazia A–P com
 * conferência de leitura de volta; anexar comprovante depois envia só o novo arquivo ao Drive e
 * atualiza apenas a coluna P da mesma linha; despesas {@code MIGRADA}, {@code LANCADA} e {@code
 * APROVADA} nunca geram evento.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import({RelogioFixoTestConfig.class, UsuarioAtualFixoConfig.class})
@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class EspelhoDespesaPagaIntegracaoTest {

  @Container @ServiceConnection
  static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer(DockerImageName.parse("postgres:16.16"));

  private static final byte[] PDF_NF = "%PDF-1.4\n% nf-084\n".getBytes(StandardCharsets.US_ASCII);
  private static final byte[] PDF_RECIBO =
      "%PDF-1.4\n% recibo-084\n".getBytes(StandardCharsets.US_ASCII);
  private static final String PLANILHA_ID = "planilha-copia-084";

  @Autowired DespesaService despesaService;
  @Autowired AprovacaoService aprovacaoService;
  @Autowired EspelhoOutboxService outboxService;
  @Autowired EspelhoEventoRepository eventos;
  @Autowired DespesaRepository despesas;
  @Autowired ComprovanteRepository comprovantes;
  @Autowired ArmazenamentoArquivos armazenamento;
  @Autowired FormatadorEspelho formatador;
  @Autowired AlertaService alertaService;
  @Autowired AlcadaRepository alcadas;
  @Autowired ContaRepository contas;
  @Autowired FornecedorRepository fornecedores;
  @Autowired CategoriaRepository categorias;
  @Autowired UsuarioRepository usuarios;
  @Autowired UsuarioAtualFixo usuarioAtual;
  @Autowired PlatformTransactionManager txManager;
  @Autowired Clock clock;

  @Test
  void pagarDespesaEnviaComprovantesAoDriveECriaLinhaEAnexarDepoisAtualizaSoColunaP() {
    alcadas.save(
        Alcada.nova(
            new BigDecimal("2000.00"),
            new BigDecimal("20000.00"),
            LocalDate.of(2025, 1, 1),
            null,
            null));
    Usuario lancador =
        usuarios.save(Usuario.novo("lanc-084@condominio.com", "Lançador", Perfil.LANCADOR));
    Usuario financeiro =
        usuarios.save(Usuario.novo("fin-084@condominio.com", "Financeiro", Perfil.FINANCEIRO));
    Categoria categoria =
        categorias.save(Categoria.nova("Manutenção FIN084", GrupoCategoria.MANUTENCAO, false));
    Fornecedor fornecedor =
        fornecedores.save(
            Fornecedor.novo(
                new FornecedorDados(
                    "Elevadores Fin084 Ltda",
                    "97458533000153",
                    TipoFornecedor.PJ,
                    categoria.getId(),
                    null,
                    SituacaoFornecedor.ATIVO),
                categoria,
                SituacaoFornecedor.ATIVO));
    Conta conta =
        contas.save(
            Conta.nova(
                new ContaDados(
                    "Sicoob FIN084",
                    "Sicoob",
                    "4340",
                    "98765-4",
                    TipoConta.CORRENTE,
                    new BigDecimal("10000.00"),
                    LocalDate.of(2025, 1, 1))));

    // 1) Lançar e aprovar NÃO geram evento de espelho.
    usuarioAtual.definir(lancador);
    Despesa despesa =
        despesaService.lancar(
            new DespesaDados(
                fornecedor.getId(),
                categoria.getId(),
                null,
                "Manutenção elevador bloco A",
                LocalDate.of(2026, 10, 1),
                "6.181",
                LocalDate.of(2026, 10, 2),
                2,
                6,
                LocalDate.of(2026, 10, 15),
                null,
                FormaPagamento.BOLETO,
                null,
                OrigemRecurso.PREVISAO_ORCAMENTARIA,
                new BigDecimal("1850.00"),
                new BigDecimal("50.00"),
                BigDecimal.ZERO,
                TipoGasto.FIXO,
                null,
                List.of(
                    new AnexoComprovante(
                        TipoComprovante.NF, new ArquivoEnviado("nf-6181.pdf", PDF_NF), null))));
    assertThat(eventos.findByFinIdOrderByIdAsc(despesa.getCodigo())).isEmpty();

    usuarioAtual.definir(financeiro);
    aprovacaoService.aprovar(despesa.getId());
    assertThat(eventos.findByFinIdOrderByIdAsc(despesa.getCodigo())).isEmpty();

    // 2) Marcar como PAGA gera exatamente 1 evento CRIAR na aba DESPESAS.
    usuarioAtual.definir(lancador);
    despesaService.marcarComoPaga(despesa.getId(), LocalDate.of(2026, 10, 14), conta.getId(), null);

    List<EspelhoEvento> filaCriar = eventos.findByFinIdOrderByIdAsc(despesa.getCodigo());
    assertThat(filaCriar).hasSize(1);
    assertThat(filaCriar.get(0).getOperacao()).isEqualTo(OperacaoEspelho.CRIAR);
    assertThat(filaCriar.get(0).getAba()).isEqualTo(AbaPlanilha.DESPESAS);
    assertThat(filaCriar.get(0).getStatus()).isEqualTo(StatusEspelhoEvento.PENDENTE);

    // 3) EnviadorEspelho envia a NF para o Drive, preenche coluna P e grava exatamente
    // Despesas!A3:P3.
    RestClient.Builder sheetsBuilder = RestClient.builder();
    MockRestServiceServer sheetsServer = MockRestServiceServer.bindTo(sheetsBuilder).build();
    RestClient.Builder driveBuilder = RestClient.builder();
    MockRestServiceServer driveServer = MockRestServiceServer.bindTo(driveBuilder).build();

    String linkNf = "https://drive.google.com/file/d/nf-drive-1/view";
    List<Object> linhaCriadaEsperada =
        new ArrayList<>(SerializadorLinhaEspelho.desserializar(filaCriar.get(0).getConteudoJson()));
    linhaCriadaEsperada.set(15, linkNf);

    esperarContratoValido(sheetsServer);
    // Drive: busca pasta -> encontra existente, envia NF.
    driveServer
        .expect(
            requestTo(
                "https://drive.teste/drive/v3/files?q=name%20%3D%20%27Comprovantes%20-%20Sistema%20Financeiro%27%20and%20mimeType%20%3D%20%27application%2Fvnd.google-apps.folder%27%20and%20trashed%20%3D%20false&fields=files(id,name)"))
        .andExpect(method(HttpMethod.GET))
        .andRespond(
            withSuccess(
                "{\"files\":[{\"id\":\"pasta-comp\",\"name\":\"Comprovantes - Sistema Financeiro\"}]}",
                MediaType.APPLICATION_JSON));
    driveServer
        .expect(
            requestTo(
                "https://drive.teste/upload/drive/v3/files?uploadType=multipart&fields=id,webViewLink"))
        .andExpect(method(HttpMethod.POST))
        .andRespond(
            withSuccess(
                "{\"id\":\"nf-drive-1\",\"webViewLink\":\"" + linkNf + "\"}",
                MediaType.APPLICATION_JSON));

    // Sheets: fin_id ausente -> coluna A (2 linhas) -> PUT A3:P3 -> metadata fin_id -> read-back
    // A3:P3.
    sheetsServer
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + PLANILHA_ID
                    + "/developerMetadata:search"))
        .andExpect(method(HttpMethod.POST))
        .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
    sheetsServer
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + PLANILHA_ID
                    + "/values/Despesas%21A%3AA?valueRenderOption=UNFORMATTED_VALUE&dateTimeRenderOption=FORMATTED_STRING"))
        .andExpect(method(HttpMethod.GET))
        .andRespond(
            withSuccess(
                "{\"values\":[[\"Carimbo de data/hora\"],[\"01/05/2025 23:20:11\"]]}",
                MediaType.APPLICATION_JSON));
    AtomicReference<String> corpoCriar = new AtomicReference<>();
    sheetsServer
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + PLANILHA_ID
                    + "/values/Despesas%21A3%3AP3?valueInputOption=USER_ENTERED"))
        .andExpect(method(HttpMethod.PUT))
        .andExpect(req -> corpoCriar.set(req.getBody().toString()))
        .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
    sheetsServer
        .expect(requestTo("https://sheets.teste/v4/spreadsheets/" + PLANILHA_ID + ":batchUpdate"))
        .andExpect(method(HttpMethod.POST))
        .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
    sheetsServer
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + PLANILHA_ID
                    + "/values/Despesas%21A3%3AP3?valueRenderOption=UNFORMATTED_VALUE&dateTimeRenderOption=FORMATTED_STRING"))
        .andExpect(method(HttpMethod.GET))
        .andRespond(
            withSuccess(jsonReadBackValido(linhaCriadaEsperada), MediaType.APPLICATION_JSON));

    EnviadorEspelho enviador = novoEnviador(sheetsBuilder, driveBuilder);
    assertThat(enviador.processarFila()).isEqualTo(1);
    driveServer.verify();
    sheetsServer.verify();

    assertThat(corpoCriar.get()).contains(linkNf).contains(",1850.00,").contains(",1900.00,");
    List<Comprovante> compsAposCriar = comprovantes.findByDespesaIdOrderByIdAsc(despesa.getId());
    assertThat(compsAposCriar).hasSize(1);
    assertThat(compsAposCriar.get(0).getUrlDriveEspelho()).isEqualTo(linkNf);

    // 4) Anexar comprovante de pagamento depois gera ATUALIZAR, envia só o novo PDF ao Drive
    // e atualiza a mesma linha 3 preservando A–O intactas e atualizando a coluna P com os 2 links.
    despesaService.anexarComprovantePagamento(
        despesa.getId(), new ArquivoEnviado("recibo-pag.pdf", PDF_RECIBO));

    List<EspelhoEvento> todosEventos = eventos.findByFinIdOrderByIdAsc(despesa.getCodigo());
    assertThat(todosEventos).hasSize(2);
    EspelhoEvento eventoAtualizar = todosEventos.get(1);
    assertThat(eventoAtualizar.getOperacao()).isEqualTo(OperacaoEspelho.ATUALIZAR);
    assertThat(eventoAtualizar.getStatus()).isEqualTo(StatusEspelhoEvento.PENDENTE);

    driveServer.reset();
    sheetsServer.reset();

    String linkRecibo = "https://drive.google.com/file/d/recibo-drive-2/view";
    List<Object> linhaAtualizadaEsperada = new ArrayList<>(linhaCriadaEsperada);
    linhaAtualizadaEsperada.set(15, linkNf + ", " + linkRecibo);

    esperarContratoValido(sheetsServer);
    // Drive recebe SOMENTE 1 upload (o recibo novo; a NF já tem urlDriveEspelho!).
    driveServer
        .expect(
            requestTo(
                "https://drive.teste/drive/v3/files?q=name%20%3D%20%27Comprovantes%20-%20Sistema%20Financeiro%27%20and%20mimeType%20%3D%20%27application%2Fvnd.google-apps.folder%27%20and%20trashed%20%3D%20false&fields=files(id,name)"))
        .andExpect(method(HttpMethod.GET))
        .andRespond(
            withSuccess(
                "{\"files\":[{\"id\":\"pasta-comp\",\"name\":\"Comprovantes - Sistema Financeiro\"}]}",
                MediaType.APPLICATION_JSON));
    driveServer
        .expect(
            requestTo(
                "https://drive.teste/upload/drive/v3/files?uploadType=multipart&fields=id,webViewLink"))
        .andExpect(method(HttpMethod.POST))
        .andRespond(
            withSuccess(
                "{\"id\":\"recibo-drive-2\",\"webViewLink\":\"" + linkRecibo + "\"}",
                MediaType.APPLICATION_JSON));

    // Sheets encontra linha 3 via fin_id e atualiza A3:P3 (A-O idênticos, só P mudou!).
    sheetsServer
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + PLANILHA_ID
                    + "/developerMetadata:search"))
        .andExpect(method(HttpMethod.POST))
        .andRespond(
            withSuccess(
                jsonMetadataEncontrado(10, 3, despesa.getCodigo()), MediaType.APPLICATION_JSON));
    AtomicReference<String> corpoAtualizar = new AtomicReference<>();
    sheetsServer
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + PLANILHA_ID
                    + "/values/Despesas%21A3%3AP3?valueInputOption=USER_ENTERED"))
        .andExpect(method(HttpMethod.PUT))
        .andExpect(req -> corpoAtualizar.set(req.getBody().toString()))
        .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
    sheetsServer
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + PLANILHA_ID
                    + "/values/Despesas%21A3%3AP3?valueRenderOption=UNFORMATTED_VALUE&dateTimeRenderOption=FORMATTED_STRING"))
        .andExpect(method(HttpMethod.GET))
        .andRespond(
            withSuccess(jsonReadBackValido(linhaAtualizadaEsperada), MediaType.APPLICATION_JSON));

    assertThat(enviador.processarFila()).isEqualTo(1);
    driveServer.verify();
    sheetsServer.verify();

    assertThat(corpoAtualizar.get()).contains(linkNf + ", " + linkRecibo);
    // Colunas A-O idênticas entre CRIAR e ATUALIZAR (apenas coluna P mudou).
    List<Object> colsCriar =
        SerializadorLinhaEspelho.desserializar(filaCriar.get(0).getConteudoJson());
    List<Object> colsAtualizar =
        SerializadorLinhaEspelho.desserializar(eventoAtualizar.getConteudoJson());
    assertThat(colsAtualizar.subList(0, 15)).isEqualTo(colsCriar.subList(0, 15));

    // 5) Despesa MIGRADA nunca gera evento de espelho.
    Despesa migrada =
        despesas.save(
            Despesa.migrada(
                "D9999",
                LocalDate.of(2025, 5, 1),
                fornecedor,
                categoria,
                null,
                conta,
                new DespesaDados(
                    fornecedor.getId(),
                    categoria.getId(),
                    null,
                    "Despesa migrada antiga",
                    LocalDate.of(2025, 4, 1),
                    "NF-MIG",
                    LocalDate.of(2025, 4, 1),
                    1,
                    1,
                    LocalDate.of(2025, 4, 10),
                    LocalDate.of(2025, 4, 10),
                    FormaPagamento.PIX,
                    conta.getId(),
                    OrigemRecurso.PREVISAO_ORCAMENTARIA,
                    new BigDecimal("100.00"),
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    TipoGasto.FIXO,
                    null,
                    List.of()),
                new BigDecimal("100.00"),
                null,
                null,
                new BigDecimal("100.00"),
                false));

    assertThat(
            outboxService.enfileirarDespesaSeAplicavel(migrada, OperacaoEspelho.CRIAR, List.of()))
        .isEmpty();
    assertThatThrownBy(
            () -> outboxService.enfileirarDespesa(migrada, OperacaoEspelho.CRIAR, List.of()))
        .isInstanceOf(ErroEspelhoException.class)
        .hasMessageContaining("migradas");
    assertThat(eventos.findByFinIdOrderByIdAsc("D9999")).isEmpty();
  }

  private EnviadorEspelho novoEnviador(
      RestClient.Builder sheetsBuilder, RestClient.Builder driveBuilder) {
    EspelhoProperties props = new EspelhoProperties();
    props.setModo(ModoEspelho.ATIVO);
    props.getPlanilha().setId(PLANILHA_ID);
    props.setSheetsBaseUrl("https://sheets.teste");
    props.setDriveBaseUrl("https://drive.teste");
    ClienteSheets sheets = new ClienteSheets(sheetsBuilder, props, () -> "token-teste");
    ClienteDrive drive = new ClienteDrive(driveBuilder, props, () -> "token-teste");
    VerificadorPlanilha verificador = new VerificadorPlanilha(sheets);
    return new EnviadorEspelho(
        props,
        eventos,
        sheets,
        drive,
        verificador,
        despesas,
        comprovantes,
        armazenamento,
        formatador,
        alertaService,
        txManager,
        clock);
  }

  private static void esperarContratoValido(MockRestServiceServer servidor) {
    servidor
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + PLANILHA_ID
                    + "?fields=properties(title,locale),sheets(properties(sheetId,title))"))
        .andExpect(method(HttpMethod.GET))
        .andRespond(
            withSuccess(
                """
                {
                  "properties": {"title": "FinRPP - Cópia", "locale": "pt_BR"},
                  "sheets": [
                    {"properties": {"sheetId": 10, "title": "Despesas"}},
                    {"properties": {"sheetId": 20, "title": "Entradas"}},
                    {"properties": {"sheetId": 30, "title": "Fundo de Reserva/Poupança"}}
                  ]
                }
                """,
                MediaType.APPLICATION_JSON));
    servidor
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + PLANILHA_ID
                    + "/values/Despesas%21A1%3AP1?valueRenderOption=UNFORMATTED_VALUE&dateTimeRenderOption=FORMATTED_STRING"))
        .andExpect(method(HttpMethod.GET))
        .andRespond(
            withSuccess(
                "{\"values\":["
                    + SerializadorLinhaEspelho.serializar(ContratoPlanilha.CABECALHOS_DESPESAS)
                    + "]}",
                MediaType.APPLICATION_JSON));
    servidor
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + PLANILHA_ID
                    + "/values/Entradas%21A1%3AI1?valueRenderOption=UNFORMATTED_VALUE&dateTimeRenderOption=FORMATTED_STRING"))
        .andExpect(method(HttpMethod.GET))
        .andRespond(
            withSuccess(
                "{\"values\":["
                    + SerializadorLinhaEspelho.serializar(ContratoPlanilha.CABECALHOS_ENTRADAS)
                    + "]}",
                MediaType.APPLICATION_JSON));
    servidor
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + PLANILHA_ID
                    + "/values/Fundo%20de%20Reserva%2FPoupan%C3%A7a%21A1%3AJ1?valueRenderOption=UNFORMATTED_VALUE&dateTimeRenderOption=FORMATTED_STRING"))
        .andExpect(method(HttpMethod.GET))
        .andRespond(
            withSuccess(
                "{\"values\":["
                    + SerializadorLinhaEspelho.serializar(ContratoPlanilha.CABECALHOS_FUNDO_RESERVA)
                    + "]}",
                MediaType.APPLICATION_JSON));
  }

  private static String jsonReadBackValido(List<Object> enviada) {
    List<Object> simuladaSheets = new ArrayList<>();
    for (Object v : enviada) {
      if (v instanceof String s && s.startsWith("'")) {
        simuladaSheets.add(s.substring(1));
      } else if (v instanceof BigDecimal bd) {
        simuladaSheets.add(bd.stripTrailingZeros());
      } else {
        simuladaSheets.add(v);
      }
    }
    while (!simuladaSheets.isEmpty() && "".equals(simuladaSheets.get(simuladaSheets.size() - 1))) {
      simuladaSheets.remove(simuladaSheets.size() - 1);
    }
    return "{\"values\":[" + SerializadorLinhaEspelho.serializar(simuladaSheets) + "]}";
  }

  private static String jsonMetadataEncontrado(int sheetId, int linha1Based, String finId) {
    return """
    {
      "matchedDeveloperMetadata": [{
        "developerMetadata": {
          "metadataKey": "fin_id",
          "metadataValue": "%s",
          "location": {
            "dimensionRange": {
              "sheetId": %d,
              "dimension": "ROWS",
              "startIndex": %d,
              "endIndex": %d
            }
          }
        }
      }]
    }
    """
        .formatted(finId, sheetId, linha1Based - 1, linha1Based);
  }
}
