package br.com.condominio.financeiro.espelho;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.alerta.AlertaService;
import br.com.condominio.financeiro.armazenamento.ArmazenamentoArquivos;
import br.com.condominio.financeiro.armazenamento.ArquivoEnviado;
import br.com.condominio.financeiro.cadastro.conta.Conta;
import br.com.condominio.financeiro.cadastro.conta.ContaDados;
import br.com.condominio.financeiro.cadastro.conta.ContaRepository;
import br.com.condominio.financeiro.cadastro.conta.TipoConta;
import br.com.condominio.financeiro.despesa.ComprovanteRepository;
import br.com.condominio.financeiro.despesa.DespesaRepository;
import br.com.condominio.financeiro.entrada.TransferenciaDados;
import br.com.condominio.financeiro.entrada.TransferenciaInterna;
import br.com.condominio.financeiro.entrada.TransferenciaInternaService;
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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.client.RestClient;

/**
 * Testes de integração da FIN-086: transferências entre conta corrente e fundo de reserva geram
 * evento na aba {@code Fundo de Reserva/Poupança} (A–J) com {@code Valor Bruto = valor + tarifa} e
 * comprovante enviado ao Drive (coluna I); transferências para Mercado Pago ficam somente no
 * sistema.
 */
@Import(UsuarioAtualFixoConfig.class)
class EspelhoFundoReservaIntegracaoTest extends IntegracaoTest {

  private static final byte[] PDF = "%PDF-1.4\n% fin086\n".getBytes(StandardCharsets.US_ASCII);
  private static final String PLANILHA_ID = "planilha-copia-086";

  @Autowired TransferenciaInternaService transferenciaService;
  @Autowired EspelhoEventoRepository eventos;
  @Autowired DespesaRepository despesas;
  @Autowired ComprovanteRepository comprovantes;
  @Autowired ArmazenamentoArquivos armazenamento;
  @Autowired FormatadorEspelho formatador;
  @Autowired AlertaService alertaService;
  @Autowired ContaRepository contas;
  @Autowired UsuarioRepository usuarios;
  @Autowired UsuarioAtualFixo usuarioAtual;
  @Autowired PlatformTransactionManager txManager;
  @Autowired Clock clock;
  @Autowired JdbcTemplate jdbc;

  private final List<Long> transferenciasCriadas = new ArrayList<>();
  private final List<String> finIdsCriados = new ArrayList<>();
  private final List<Long> contasCriadas = new ArrayList<>();
  private final List<Long> usuariosCriados = new ArrayList<>();

  @AfterEach
  void limpar() {
    for (String finId : finIdsCriados) {
      jdbc.update("DELETE FROM espelho_evento WHERE fin_id = ?", finId);
    }
    for (Long id : transferenciasCriadas) {
      jdbc.update("DELETE FROM comprovante WHERE transferencia_id = ?", id);
      jdbc.update("DELETE FROM transferencia_interna WHERE id = ?", id);
    }
    for (Long id : contasCriadas) {
      jdbc.update("DELETE FROM conta WHERE id = ?", id);
    }
    for (Long id : usuariosCriados) {
      jdbc.update("DELETE FROM usuario WHERE id = ?", id);
    }
    finIdsCriados.clear();
    transferenciasCriadas.clear();
    contasCriadas.clear();
    usuariosCriados.clear();
  }

  @Test
  void resgateComTarifaEAplicacaoGeramEventoNoFundoEMercadoPagoNaoGera() {
    jdbc.update("DELETE FROM espelho_evento WHERE status = 'PENDENTE'");

    Usuario lancador =
        usuarios.save(Usuario.novo("lanc-086@condominio.com", "Lançador 086", Perfil.LANCADOR));
    usuariosCriados.add(lancador.getId());

    Conta corrente = criarConta("Sicoob CC 086", "Sicoob", "86001-1", TipoConta.CORRENTE);
    Conta fundo =
        criarConta("RDC Fundo 086", "Sicoob", "86001-2", TipoConta.APLICACAO_FUNDO_RESERVA);
    Conta mercadoPago =
        criarConta("Mercado Pago 086", "Mercado Pago", "mp-086", TipoConta.CARTEIRA_DIGITAL);

    usuarioAtual.definir(lancador);

    // 1) Resgate de R$ 923,00 com tarifa de R$ 15,05 -> Valor Bruto R$ 938,05, Movimentação
    // "Resgate".
    TransferenciaInterna resgate =
        transferenciaService.registrar(
            new TransferenciaDados(
                LocalDate.of(2026, 10, 14),
                LocalDate.of(2026, 10, 1),
                fundo.getId(),
                corrente.getId(),
                new BigDecimal("923.00"),
                new BigDecimal("15.05"),
                "Resgate emergencial bomba",
                new ArquivoEnviado("resgate.pdf", PDF)));
    transferenciasCriadas.add(resgate.getId());
    finIdsCriados.add(resgate.getCodigo());

    List<EspelhoEvento> evResgate = eventos.findByFinIdOrderByIdAsc(resgate.getCodigo());
    assertThat(evResgate).hasSize(1);
    assertThat(evResgate.get(0).getAba()).isEqualTo(AbaPlanilha.FUNDO_RESERVA);
    assertThat(evResgate.get(0).getOperacao()).isEqualTo(OperacaoEspelho.CRIAR);
    List<Object> colsResgate =
        SerializadorLinhaEspelho.desserializar(evResgate.get(0).getConteudoJson());
    assertThat(colsResgate).hasSize(10);
    assertThat(colsResgate.get(1)).isEqualTo("Resgate");
    assertThat(colsResgate.get(2)).isEqualTo("Fundo de Reserva (10%)");
    assertThat(colsResgate.get(3)).isEqualTo("14/10/2026");
    assertThat(new BigDecimal(colsResgate.get(4).toString())).isEqualByComparingTo("923.00");
    assertThat(new BigDecimal(colsResgate.get(5).toString())).isEqualByComparingTo("15.05");
    assertThat(new BigDecimal(colsResgate.get(6).toString())).isEqualByComparingTo("938.05");
    assertThat(colsResgate.get(7)).isEqualTo("RESGATE EMERGENCIAL BOMBA");
    assertThat(colsResgate.get(9)).isEqualTo("Outubro");

    // Processa no EnviadorEspelho -> envia PDF ao Drive (col I índice 8) e grava A3:J3.
    RestClient.Builder sheetsBuilder = RestClient.builder();
    MockRestServiceServer sheetsServer = MockRestServiceServer.bindTo(sheetsBuilder).build();
    RestClient.Builder driveBuilder = RestClient.builder();
    MockRestServiceServer driveServer = MockRestServiceServer.bindTo(driveBuilder).build();

    String linkDrive = "https://drive.google.com/file/d/fundo-86/view";
    List<Object> linhaEsperada = new ArrayList<>(colsResgate);
    linhaEsperada.set(8, linkDrive);

    esperarContratoValido(sheetsServer);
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
                "{\"id\":\"fundo-86\",\"webViewLink\":\"" + linkDrive + "\"}",
                MediaType.APPLICATION_JSON));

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
                    + "/values/Fundo%20de%20Reserva%2FPoupan%C3%A7a%21A%3AA?valueRenderOption=UNFORMATTED_VALUE&dateTimeRenderOption=FORMATTED_STRING"))
        .andExpect(method(HttpMethod.GET))
        .andRespond(
            withSuccess(
                "{\"values\":[[\"Carimbo de data/hora\"],[\"01/10/2026 10:00:00\"]]}",
                MediaType.APPLICATION_JSON));
    AtomicReference<String> corpoPut = new AtomicReference<>();
    sheetsServer
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + PLANILHA_ID
                    + "/values/Fundo%20de%20Reserva%2FPoupan%C3%A7a%21A3%3AJ3?valueInputOption=USER_ENTERED"))
        .andExpect(method(HttpMethod.PUT))
        .andExpect(req -> corpoPut.set(req.getBody().toString()))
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
                    + "/values/Fundo%20de%20Reserva%2FPoupan%C3%A7a%21A3%3AJ3?valueRenderOption=UNFORMATTED_VALUE&dateTimeRenderOption=FORMATTED_STRING"))
        .andExpect(method(HttpMethod.GET))
        .andRespond(withSuccess(jsonReadBackValido(linhaEsperada), MediaType.APPLICATION_JSON));

    EnviadorEspelho enviador = novoEnviador(sheetsBuilder, driveBuilder);
    assertThat(enviador.processarFila()).isEqualTo(1);
    driveServer.verify();
    sheetsServer.verify();
    assertThat(corpoPut.get())
        .contains("Resgate")
        .contains("923.00")
        .contains("15.05")
        .contains("938.05")
        .contains(linkDrive);

    // 2) Aplicação no fundo de reserva -> Movimentação "Aplicação", tarifa 0, Valor Bruto = Valor.
    TransferenciaInterna aplicacao =
        transferenciaService.registrar(
            new TransferenciaDados(
                LocalDate.of(2026, 10, 20),
                LocalDate.of(2026, 10, 1),
                corrente.getId(),
                fundo.getId(),
                new BigDecimal("2500.00"),
                BigDecimal.ZERO,
                "Depósito mensal 10%",
                null));
    transferenciasCriadas.add(aplicacao.getId());
    finIdsCriados.add(aplicacao.getCodigo());

    List<EspelhoEvento> evAplicacao = eventos.findByFinIdOrderByIdAsc(aplicacao.getCodigo());
    assertThat(evAplicacao).hasSize(1);
    List<Object> colsAplicacao =
        SerializadorLinhaEspelho.desserializar(evAplicacao.get(0).getConteudoJson());
    assertThat(colsAplicacao.get(1)).isEqualTo("Aplicação");
    assertThat(new BigDecimal(colsAplicacao.get(6).toString())).isEqualByComparingTo("2500.00");

    // 3) Transferência Sicoob -> Mercado Pago NÃO gera evento de espelho.
    TransferenciaInterna mp =
        transferenciaService.registrar(
            new TransferenciaDados(
                LocalDate.of(2026, 10, 21),
                LocalDate.of(2026, 10, 1),
                corrente.getId(),
                mercadoPago.getId(),
                new BigDecimal("300.00"),
                BigDecimal.ZERO,
                "Recarga compras Mercado Livre",
                null));
    transferenciasCriadas.add(mp.getId());
    finIdsCriados.add(mp.getCodigo());

    assertThat(eventos.findByFinIdOrderByIdAsc(mp.getCodigo())).isEmpty();
  }

  private Conta criarConta(String nome, String banco, String numero, TipoConta tipo) {
    Conta c =
        contas.save(
            Conta.nova(
                new ContaDados(
                    nome, banco, "4340", numero, tipo, BigDecimal.ZERO, LocalDate.of(2025, 1, 1))));
    contasCriadas.add(c.getId());
    return c;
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
      if (v instanceof BigDecimal bd) {
        simuladaSheets.add(bd.stripTrailingZeros());
      } else {
        simuladaSheets.add(v);
      }
    }
    return "{\"values\":[" + SerializadorLinhaEspelho.serializar(simuladaSheets) + "]}";
  }
}
