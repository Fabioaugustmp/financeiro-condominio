package br.com.condominio.financeiro.espelho;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import br.com.condominio.financeiro.RelogioFixoTestConfig;
import br.com.condominio.financeiro.cadastro.conta.Conta;
import br.com.condominio.financeiro.cadastro.conta.ContaDados;
import br.com.condominio.financeiro.cadastro.conta.ContaRepository;
import br.com.condominio.financeiro.cadastro.conta.TipoConta;
import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.despesa.ComprovanteRepository;
import br.com.condominio.financeiro.despesa.DespesaRepository;
import br.com.condominio.financeiro.entrada.Entrada;
import br.com.condominio.financeiro.entrada.EntradaDados;
import br.com.condominio.financeiro.entrada.EntradaRepository;
import br.com.condominio.financeiro.entrada.EntradaService;
import br.com.condominio.financeiro.entrada.FormaRecebimento;
import br.com.condominio.financeiro.entrada.OrigemEntrada;
import br.com.condominio.financeiro.entrada.TransferenciaInternaRepository;
import br.com.condominio.financeiro.extrato.ConciliacaoService;
import br.com.condominio.financeiro.extrato.ImportacaoExtratoService;
import br.com.condominio.financeiro.fechamento.ChecklistFechamento;
import br.com.condominio.financeiro.fechamento.ChecklistFechamentoService;
import br.com.condominio.financeiro.fechamento.EstadoPreCondicao;
import br.com.condominio.financeiro.fechamento.FechamentoService;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixo;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixoConfig;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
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
import org.springframework.web.client.RestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Testes da FIN-088: alterar um valor à mão na cópia da planilha gera divergência na conferência,
 * lista linhas digitadas à mão após a data de virada e impede o fechamento do mês até ser
 * resolvida.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import({RelogioFixoTestConfig.class, UsuarioAtualFixoConfig.class})
@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ConferenciaEspelhoIntegracaoTest {

  @Container @ServiceConnection
  static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer(DockerImageName.parse("postgres:16.16"));

  private static final String PLANILHA_ID = "planilha-copia-088";
  private static final YearMonth OUTUBRO_2026 = YearMonth.of(2026, 10);

  @Autowired EntradaService entradaService;
  @Autowired ImportacaoExtratoService importacaoService;
  @Autowired ConciliacaoService conciliacaoService;
  @Autowired ChecklistFechamentoService checklistService;
  @Autowired FechamentoService fechamentoService;
  @Autowired ConferenciaEspelhoService conferenciaSpring;
  @Autowired EspelhoEventoRepository eventos;
  @Autowired FormatadorEspelho formatador;
  @Autowired DespesaRepository despesas;
  @Autowired EntradaRepository entradas;
  @Autowired TransferenciaInternaRepository transferencias;
  @Autowired ComprovanteRepository comprovantes;
  @Autowired ContaRepository contas;
  @Autowired UsuarioRepository usuarios;
  @Autowired UsuarioAtualFixo usuarioAtual;
  @Autowired Clock clock;

  @Test
  void alterarValorAMaoNaPlanilhaGeraDivergenciaEImpedeFechamentoAteResolver() {
    Usuario lancador =
        usuarios.save(Usuario.novo("lanc-088@condominio.com", "Lançador", Perfil.LANCADOR));
    Usuario financeiro =
        usuarios.save(Usuario.novo("fin-088@condominio.com", "Financeiro", Perfil.FINANCEIRO));
    Conta conta =
        contas.save(
            Conta.nova(
                new ContaDados(
                    "Sicoob FIN088",
                    "Sicoob",
                    "4340",
                    "88001-1",
                    TipoConta.CORRENTE,
                    new BigDecimal("1000.00"),
                    LocalDate.of(2025, 1, 1))));

    // Lança entrada de R$ 500,00 em 10/2026, marca evento como ENVIADO e concilia extrato.
    usuarioAtual.definir(lancador);
    Entrada entrada =
        entradaService.lancar(
            new EntradaDados(
                LocalDate.of(2026, 10, 10),
                conta.getId(),
                "Morador 101",
                FormaRecebimento.PIX,
                OrigemEntrada.RESERVA_AREA_COMUM,
                "Reserva churrasqueira",
                new BigDecimal("500.00"),
                LocalDate.of(2026, 10, 1),
                null));

    EspelhoEvento ev = eventos.findByFinIdOrderByIdAsc(entrada.getCodigo()).get(0);
    ev.marcarEnviado(2, OffsetDateTime.now(clock));
    eventos.save(ev);

    usuarioAtual.definir(financeiro);
    String ofx =
        """
        OFXHEADER:100
        DATA:OFXSGML
        CHARSET:1252
        <OFX>
        <BANKMSGSRSV1><STMTTRNRS><STMTRS>
        <BANKACCTFROM><ACCTID>88001-1</ACCTID></BANKACCTFROM>
        <BANKTRANLIST>
        <DTSTART>20261001
        <DTEND>20261031
        <STMTTRN><DTPOSTED>20261010100000[-3:BRT]<TRNAMT>500.00<FITID>FIT-88-1<MEMO>PIX MORADOR</STMTTRN>
        </BANKTRANLIST>
        <LEDGERBAL><BALAMT>1500.00<DTASOF>20261031</LEDGERBAL>
        </STMTRS></STMTTRNRS></BANKMSGSRSV1>
        </OFX>
        """;
    importacaoService.importar("out-88.ofx", ofx.getBytes(StandardCharsets.ISO_8859_1), null);
    conciliacaoService.conciliarAutomaticamente(conta.getId());

    // Antes da divergência, todas as 5 pré-condições do checklist estão verdes.
    assertThat(checklistService.avaliar(OUTUBRO_2026).prontoParaFechar()).isTrue();

    // Simula alteração manual na planilha: valor da entrada E0001 alterado de 500 para 450,
    // além de uma linha digitada à mão após a data de virada (01/10/2026) sem fin_id!
    List<Object> linhaAdulterada =
        new ArrayList<>(SerializadorLinhaEspelho.desserializar(ev.getConteudoJson()));
    linhaAdulterada.set(2, new BigDecimal("450.00"));
    List<Object> linhaManual =
        List.of(
            "15/10/2026 09:00:00",
            "DIGITADO A MAO",
            new BigDecimal("99.00"),
            "15/10/2026",
            "AVULSO",
            "Pix",
            "Entradas Eventuais",
            "",
            "Outubro");

    RestClient.Builder builder = RestClient.builder();
    MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    esperarContratoValido(server);

    // Aba Despesas: linha 2 com fin_id desconhecido ("D9999").
    server
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + PLANILHA_ID
                    + "/developerMetadata:search"))
        .andExpect(method(HttpMethod.POST))
        .andRespond(
            withSuccess(jsonMetadataEncontrado(10, 2, "D9999"), MediaType.APPLICATION_JSON));
    server
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + PLANILHA_ID
                    + "/values/Despesas%21A2%3AP?valueRenderOption=UNFORMATTED_VALUE&dateTimeRenderOption=FORMATTED_STRING"))
        .andExpect(method(HttpMethod.GET))
        .andRespond(
            withSuccess(
                "{\"values\":[[\"01/10/2026 10:00:00\",\"FORN\",\"DESC\",100]]}",
                MediaType.APPLICATION_JSON));

    // Aba Entradas: linha 2 tem fin_id = E0001 (adulterada), linha 3 sem fin_id após virada.
    server
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + PLANILHA_ID
                    + "/developerMetadata:search"))
        .andExpect(method(HttpMethod.POST))
        .andRespond(
            withSuccess(
                jsonMetadataEncontrado(20, 2, entrada.getCodigo()), MediaType.APPLICATION_JSON));
    server
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + PLANILHA_ID
                    + "/values/Entradas%21A2%3AI?valueRenderOption=UNFORMATTED_VALUE&dateTimeRenderOption=FORMATTED_STRING"))
        .andExpect(method(HttpMethod.GET))
        .andRespond(
            withSuccess(
                "{\"values\":["
                    + SerializadorLinhaEspelho.serializar(linhaAdulterada)
                    + ","
                    + SerializadorLinhaEspelho.serializar(linhaManual)
                    + "]}",
                MediaType.APPLICATION_JSON));

    // Aba Fundo de Reserva: vazia.
    server
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + PLANILHA_ID
                    + "/developerMetadata:search"))
        .andExpect(method(HttpMethod.POST))
        .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
    server
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + PLANILHA_ID
                    + "/values/Fundo%20de%20Reserva%2FPoupan%C3%A7a%21A2%3AJ?valueRenderOption=UNFORMATTED_VALUE&dateTimeRenderOption=FORMATTED_STRING"))
        .andExpect(method(HttpMethod.GET))
        .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

    EspelhoProperties props = new EspelhoProperties();
    props.setModo(ModoEspelho.ATIVO);
    props.getPlanilha().setId(PLANILHA_ID);
    props.setSheetsBaseUrl("https://sheets.teste");
    props.setDataVirada(LocalDate.of(2026, 10, 1));
    ClienteSheets sheets = new ClienteSheets(builder, props, () -> "token");
    ConferenciaEspelhoService conferencia =
        new ConferenciaEspelhoService(
            props,
            eventos,
            sheets,
            new VerificadorPlanilha(sheets),
            formatador,
            despesas,
            entradas,
            transferencias,
            comprovantes,
            clock);

    ResultadoConferenciaEspelho resultado = conferencia.conferir();
    server.verify();

    assertThat(resultado.semProblemas()).isFalse();
    assertThat(resultado.divergencias()).hasSize(2);
    assertThat(resultado.divergencias())
        .extracting(ResultadoConferenciaEspelho.DivergenciaEspelho::finId)
        .containsExactlyInAnyOrder(entrada.getCodigo(), "D9999");
    assertThat(resultado.linhasSemFinId()).hasSize(1);
    assertThat(resultado.linhasSemFinId().get(0).resumo()).isEqualTo("DIGITADO A MAO");

    // A conferência marcou o evento como DIVERGENTE -> 5ª pré-condição bloqueia o fechamento!
    ChecklistFechamento checklist = checklistService.avaliar(OUTUBRO_2026);
    assertThat(checklist.prontoParaFechar()).isFalse();
    assertThat(checklist.item(VerificadorPreCondicaoEspelho.COD_ESPELHO_ATUALIZADO).estado())
        .isEqualTo(EstadoPreCondicao.ERRO);

    assertThatThrownBy(() -> fechamentoService.fechar(OUTUBRO_2026, null))
        .isInstanceOf(CampoInvalidoException.class)
        .hasMessageContaining("Planilha FinRPP atualizada");

    // Resolvida a divergência (reenviado com sucesso), o fechamento volta a ser permitido.
    EspelhoEvento resolvido = eventos.findById(ev.getId()).orElseThrow();
    resolvido.marcarEnviado(2, OffsetDateTime.now(clock));
    eventos.save(resolvido);
    assertThat(checklistService.avaliar(OUTUBRO_2026).prontoParaFechar()).isTrue();

    // Em modo DESLIGADO, a conferência não chama APIs do Google e devolve sem erros.
    ResultadoConferenciaEspelho resDesligado = conferenciaSpring.conferirAgendado();
    assertThat(resDesligado.modoAtivo()).isFalse();
    assertThat(conferenciaSpring.ultimaConferencia()).isPresent();

    // Contrato divergente (localidade inválida) devolve problemasContrato sem ler linhas.
    RestClient.Builder builderInv = RestClient.builder();
    MockRestServiceServer serverInv = MockRestServiceServer.bindTo(builderInv).build();
    serverInv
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
                  "properties": {"title": "FinRPP", "locale": "en_US"},
                  "sheets": []
                }
                """,
                MediaType.APPLICATION_JSON));
    ClienteSheets sheetsInv = new ClienteSheets(builderInv, props, () -> "token");
    ConferenciaEspelhoService confInv =
        new ConferenciaEspelhoService(
            props,
            eventos,
            sheetsInv,
            new VerificadorPlanilha(sheetsInv),
            formatador,
            despesas,
            entradas,
            transferencias,
            comprovantes,
            clock);
    ResultadoConferenciaEspelho resInv = confInv.conferir();
    serverInv.verify();
    assertThat(resInv.problemasContrato()).isNotEmpty();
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
