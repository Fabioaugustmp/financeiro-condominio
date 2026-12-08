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
import br.com.condominio.financeiro.entrada.Entrada;
import br.com.condominio.financeiro.entrada.EntradaDados;
import br.com.condominio.financeiro.entrada.EntradaService;
import br.com.condominio.financeiro.entrada.FormaRecebimento;
import br.com.condominio.financeiro.entrada.OrigemEntrada;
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
 * Testes de integração da FIN-085: entradas lançadas geram eventos na aba {@code Entradas} (A–I),
 * correção gera {@code ATUALIZAR} preservando o carimbo da coluna A, {@code TRANSFERENCIA_INTERNA}
 * nunca gera evento, repasse/adiantamento da garantidora viram {@code Garantidora de Crédito} e
 * reserva de churrasqueira vira {@code Entradas Eventuais}.
 */
@Import(UsuarioAtualFixoConfig.class)
class EspelhoEntradasIntegracaoTest extends IntegracaoTest {

  private static final byte[] PDF = "%PDF-1.4\n% fin085\n".getBytes(StandardCharsets.US_ASCII);
  private static final String PLANILHA_ID = "planilha-copia-085";

  @Autowired EntradaService entradaService;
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

  private final List<Long> entradasCriadas = new ArrayList<>();
  private final List<String> finIdsCriados = new ArrayList<>();
  private final List<Long> contasCriadas = new ArrayList<>();
  private final List<Long> usuariosCriados = new ArrayList<>();

  @AfterEach
  void limpar() {
    for (String finId : finIdsCriados) {
      jdbc.update("DELETE FROM espelho_evento WHERE fin_id = ?", finId);
    }
    for (Long entradaId : entradasCriadas) {
      jdbc.update("DELETE FROM comprovante WHERE entrada_id = ?", entradaId);
      jdbc.update("DELETE FROM entrada WHERE id = ?", entradaId);
    }
    for (Long contaId : contasCriadas) {
      jdbc.update("DELETE FROM conta WHERE id = ?", contaId);
    }
    for (Long usuarioId : usuariosCriados) {
      jdbc.update("DELETE FROM usuario WHERE id = ?", usuarioId);
    }
    finIdsCriados.clear();
    entradasCriadas.clear();
    contasCriadas.clear();
    usuariosCriados.clear();
  }

  @Test
  void espelhaEntradasComTipoCorretoAtualizaMesmaLinhaEIgnoraTransferenciaInterna() {
    jdbc.update("DELETE FROM espelho_evento WHERE status = 'PENDENTE'");

    Usuario lancador =
        usuarios.save(Usuario.novo("lanc-085@condominio.com", "Lançador 085", Perfil.LANCADOR));
    usuariosCriados.add(lancador.getId());
    Conta conta =
        contas.save(
            Conta.nova(
                new ContaDados(
                    "Sicoob FIN085",
                    "Sicoob",
                    "4340",
                    "85001-1",
                    TipoConta.CORRENTE,
                    new BigDecimal("10000.00"),
                    LocalDate.of(2025, 1, 1))));
    contasCriadas.add(conta.getId());

    usuarioAtual.definir(lancador);

    // 1) Repasse da garantidora -> "Garantidora de Crédito", com comprovante PDF.
    Entrada repasse =
        entradaService.lancar(
            new EntradaDados(
                LocalDate.of(2026, 10, 10),
                conta.getId(),
                "Assiscon Garantidora",
                FormaRecebimento.PIX,
                OrigemEntrada.GARANTIDORA_REPASSE,
                "Repasse cotas outubro",
                new BigDecimal("180000.00"),
                LocalDate.of(2026, 10, 1),
                new ArquivoEnviado("repasse.pdf", PDF)));
    entradasCriadas.add(repasse.getId());
    finIdsCriados.add(repasse.getCodigo());

    List<EspelhoEvento> evRepasse = eventos.findByFinIdOrderByIdAsc(repasse.getCodigo());
    assertThat(evRepasse).hasSize(1);
    assertThat(evRepasse.get(0).getAba()).isEqualTo(AbaPlanilha.ENTRADAS);
    assertThat(evRepasse.get(0).getOperacao()).isEqualTo(OperacaoEspelho.CRIAR);
    List<Object> colsRepasse =
        SerializadorLinhaEspelho.desserializar(evRepasse.get(0).getConteudoJson());
    assertThat(colsRepasse).hasSize(9);
    assertThat(colsRepasse.get(1)).isEqualTo("ASSISCON GARANTIDORA");
    assertThat(colsRepasse.get(5)).isEqualTo("Pix");
    assertThat(colsRepasse.get(6)).isEqualTo("Garantidora de Crédito");
    assertThat(colsRepasse.get(8)).isEqualTo("Outubro");

    // Processa no EnviadorEspelho -> envia PDF ao Drive (col H índice 7) e grava Entradas!A3:I3.
    RestClient.Builder sheetsBuilder = RestClient.builder();
    MockRestServiceServer sheetsServer = MockRestServiceServer.bindTo(sheetsBuilder).build();
    RestClient.Builder driveBuilder = RestClient.builder();
    MockRestServiceServer driveServer = MockRestServiceServer.bindTo(driveBuilder).build();

    String linkDrive = "https://drive.google.com/file/d/ent-85/view";
    List<Object> linhaEsperada = new ArrayList<>(colsRepasse);
    linhaEsperada.set(7, linkDrive);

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
                "{\"id\":\"ent-85\",\"webViewLink\":\"" + linkDrive + "\"}",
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
                    + "/values/Entradas%21A%3AA?valueRenderOption=UNFORMATTED_VALUE&dateTimeRenderOption=FORMATTED_STRING"))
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
                    + "/values/Entradas%21A3%3AI3?valueInputOption=USER_ENTERED"))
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
                    + "/values/Entradas%21A3%3AI3?valueRenderOption=UNFORMATTED_VALUE&dateTimeRenderOption=FORMATTED_STRING"))
        .andExpect(method(HttpMethod.GET))
        .andRespond(withSuccess(jsonReadBackValido(linhaEsperada), MediaType.APPLICATION_JSON));

    EnviadorEspelho enviador = novoEnviador(sheetsBuilder, driveBuilder);
    assertThat(enviador.processarFila()).isEqualTo(1);
    driveServer.verify();
    sheetsServer.verify();
    assertThat(corpoPut.get()).contains("Garantidora de Crédito").contains(linkDrive);

    // 2) Correção da entrada gera ATUALIZAR preservando carimbo original (col A).
    entradaService.alterar(
        repasse.getId(),
        new EntradaDados(
            LocalDate.of(2026, 10, 10),
            conta.getId(),
            "Assiscon Garantidora",
            FormaRecebimento.TED,
            OrigemEntrada.GARANTIDORA_REPASSE,
            "Repasse cotas outubro ajustado",
            new BigDecimal("180500.00"),
            LocalDate.of(2026, 10, 1),
            null));
    List<EspelhoEvento> evAposEdicao = eventos.findByFinIdOrderByIdAsc(repasse.getCodigo());
    assertThat(evAposEdicao).hasSize(2);
    assertThat(evAposEdicao.get(1).getOperacao()).isEqualTo(OperacaoEspelho.ATUALIZAR);
    List<Object> colsAtualizar =
        SerializadorLinhaEspelho.desserializar(evAposEdicao.get(1).getConteudoJson());
    assertThat(colsAtualizar.get(0)).isEqualTo(colsRepasse.get(0));
    assertThat(colsAtualizar.get(5)).isEqualTo("TED");
    assertThat(colsAtualizar.get(7)).isEqualTo(linkDrive);

    // 3) Reserva de churrasqueira -> "Entradas Eventuais".
    Entrada churrasqueira =
        entradaService.lancar(
            new EntradaDados(
                LocalDate.of(2026, 10, 15),
                conta.getId(),
                "Morador Apto 302",
                FormaRecebimento.PIX,
                OrigemEntrada.RESERVA_AREA_COMUM,
                "Reserva da churrasqueira",
                new BigDecimal("150.00"),
                LocalDate.of(2026, 10, 1),
                null));
    entradasCriadas.add(churrasqueira.getId());
    finIdsCriados.add(churrasqueira.getCodigo());

    List<EspelhoEvento> evChurras = eventos.findByFinIdOrderByIdAsc(churrasqueira.getCodigo());
    assertThat(evChurras).hasSize(1);
    List<Object> colsChurras =
        SerializadorLinhaEspelho.desserializar(evChurras.get(0).getConteudoJson());
    assertThat(colsChurras.get(6)).isEqualTo("Entradas Eventuais");

    // 4) Origem TRANSFERENCIA_INTERNA nunca gera evento de espelho.
    Entrada interna =
        entradaService.lancar(
            new EntradaDados(
                LocalDate.of(2026, 10, 16),
                conta.getId(),
                "Conta Sicoob",
                FormaRecebimento.PIX,
                OrigemEntrada.TRANSFERENCIA_INTERNA,
                "Transferência interna",
                new BigDecimal("500.00"),
                LocalDate.of(2026, 10, 1),
                null));
    entradasCriadas.add(interna.getId());
    finIdsCriados.add(interna.getCodigo());

    assertThat(eventos.findByFinIdOrderByIdAsc(interna.getCodigo())).isEmpty();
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
