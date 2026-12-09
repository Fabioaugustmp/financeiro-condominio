package br.com.condominio.financeiro.espelho;

import static org.assertj.core.api.Assertions.assertThat;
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
import br.com.condominio.financeiro.despesa.ComprovanteRepository;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaDados;
import br.com.condominio.financeiro.despesa.DespesaRepository;
import br.com.condominio.financeiro.despesa.DespesaService;
import br.com.condominio.financeiro.despesa.FormaPagamento;
import br.com.condominio.financeiro.despesa.OrigemRecurso;
import br.com.condominio.financeiro.despesa.TipoComprovante;
import br.com.condominio.financeiro.despesa.TipoGasto;
import br.com.condominio.financeiro.entrada.Entrada;
import br.com.condominio.financeiro.entrada.EntradaDados;
import br.com.condominio.financeiro.entrada.EntradaService;
import br.com.condominio.financeiro.entrada.FormaRecebimento;
import br.com.condominio.financeiro.entrada.OrigemEntrada;
import br.com.condominio.financeiro.fechamento.Fechamento;
import br.com.condominio.financeiro.fechamento.FechamentoRepository;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.client.RestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Testes da FIN-087: estorno de despesa ou entrada já espelhada cria nova linha com valores
 * negativos e descrição {@code ESTORNO DE <código>: <motivo>}, sem alterar a linha original, de
 * modo que a soma das duas linhas na planilha é zero.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import({RelogioFixoTestConfig.class, UsuarioAtualFixoConfig.class})
@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class EspelhoEstornosIntegracaoTest {

  @Container @ServiceConnection
  static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer(DockerImageName.parse("postgres:16.16"));

  private static final byte[] PDF = "%PDF-1.4\n% fin087\n".getBytes(StandardCharsets.US_ASCII);
  private static final String PLANILHA_ID = "planilha-copia-087";

  @Autowired DespesaService despesaService;
  @Autowired AprovacaoService aprovacaoService;
  @Autowired EntradaService entradaService;
  @Autowired FechamentoRepository fechamentos;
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
  void estornoDeDespesaEEntradaCriaNovaLinhaNegativaSomandoZeroSemAlterarOriginal() {
    alcadas.save(
        Alcada.nova(
            new BigDecimal("2000.00"),
            new BigDecimal("20000.00"),
            LocalDate.of(2025, 1, 1),
            null,
            null));
    Usuario lancador =
        usuarios.save(Usuario.novo("lanc-087@condominio.com", "Lançador", Perfil.LANCADOR));
    Usuario financeiro =
        usuarios.save(Usuario.novo("fin-087@condominio.com", "Financeiro", Perfil.FINANCEIRO));
    Conta conta =
        contas.save(
            Conta.nova(
                new ContaDados(
                    "Sicoob FIN087",
                    "Sicoob",
                    "4340",
                    "87001-1",
                    TipoConta.CORRENTE,
                    new BigDecimal("10000.00"),
                    LocalDate.of(2025, 1, 1))));
    Categoria cat =
        categorias.save(Categoria.nova("Manutenção FIN087", GrupoCategoria.MANUTENCAO, false));
    Fornecedor forn =
        fornecedores.save(
            Fornecedor.novo(
                new FornecedorDados(
                    "Fornecedor FIN087 LTDA",
                    "97458533000153",
                    TipoFornecedor.PJ,
                    cat.getId(),
                    null,
                    SituacaoFornecedor.ATIVO),
                cat,
                SituacaoFornecedor.ATIVO));

    // 1) Despesa paga em setembro/2026: líquido 1850 + ISS 50 + federal 100 = 2000.
    usuarioAtual.definir(lancador);
    Despesa despesaOrig =
        despesaService.lancar(
            new DespesaDados(
                forn.getId(),
                cat.getId(),
                null,
                "Serviço mensal",
                LocalDate.of(2026, 9, 1),
                "NF-87-1",
                LocalDate.of(2026, 9, 2),
                1,
                1,
                LocalDate.of(2026, 9, 15),
                null,
                FormaPagamento.BOLETO,
                null,
                OrigemRecurso.PREVISAO_ORCAMENTARIA,
                new BigDecimal("1850.00"),
                new BigDecimal("50.00"),
                new BigDecimal("100.00"),
                TipoGasto.FIXO,
                null,
                List.of(
                    new AnexoComprovante(
                        TipoComprovante.NF, new ArquivoEnviado("nf.pdf", PDF), null))));
    usuarioAtual.definir(financeiro);
    aprovacaoService.aprovar(despesaOrig.getId());
    usuarioAtual.definir(lancador);
    despesaService.marcarComoPaga(
        despesaOrig.getId(), LocalDate.of(2026, 9, 15), conta.getId(), null);

    // Entrada em setembro/2026: 500,00.
    Entrada entradaOrig =
        entradaService.lancar(
            new EntradaDados(
                LocalDate.of(2026, 9, 10),
                conta.getId(),
                "Morador 401",
                FormaRecebimento.PIX,
                OrigemEntrada.RESERVA_AREA_COMUM,
                "Reserva salão",
                new BigDecimal("500.00"),
                LocalDate.of(2026, 9, 1),
                null));

    // Entrada TRANSFERENCIA_INTERNA (nunca espelhada).
    Entrada entradaInterna =
        entradaService.lancar(
            new EntradaDados(
                LocalDate.of(2026, 9, 12),
                conta.getId(),
                "Conta interna",
                FormaRecebimento.PIX,
                OrigemEntrada.TRANSFERENCIA_INTERNA,
                "Transferência",
                new BigDecimal("300.00"),
                LocalDate.of(2026, 9, 1),
                null));

    // Fecha setembro/2026.
    fechamentos.save(
        Fechamento.fechar(
            LocalDate.of(2026, 9, 1), financeiro, OffsetDateTime.now(clock), "[]", null));

    // 2) Estorna despesa e entrada em outubro/2026.
    Despesa estornoDesp =
        despesaService.estornar(
            despesaOrig.getId(), LocalDate.of(2026, 10, 1), "Cobrança em duplicidade");
    usuarioAtual.definir(financeiro);
    aprovacaoService.aprovar(estornoDesp.getId());
    usuarioAtual.definir(lancador);
    despesaService.marcarComoPaga(
        estornoDesp.getId(), LocalDate.of(2026, 10, 5), conta.getId(), null);

    Entrada estornoEnt =
        entradaService.estornar(
            entradaOrig.getId(),
            LocalDate.of(2026, 10, 6),
            LocalDate.of(2026, 10, 1),
            "Cancelamento da reserva");
    Entrada estornoInterna =
        entradaService.estornar(
            entradaInterna.getId(),
            LocalDate.of(2026, 10, 6),
            LocalDate.of(2026, 10, 1),
            "Ajuste interno");

    // 3) Confere eventos outbox: originais têm 1 CRIAR, estornos têm 1 CRIAR próprio; interna 0.
    List<EspelhoEvento> evDespOrig = eventos.findByFinIdOrderByIdAsc(despesaOrig.getCodigo());
    List<EspelhoEvento> evDespEst = eventos.findByFinIdOrderByIdAsc(estornoDesp.getCodigo());
    assertThat(evDespOrig).hasSize(1);
    assertThat(evDespEst).hasSize(1);
    assertThat(evDespEst.get(0).getOperacao()).isEqualTo(OperacaoEspelho.CRIAR);

    List<Object> linhaDespOrig =
        SerializadorLinhaEspelho.desserializar(evDespOrig.get(0).getConteudoJson());
    List<Object> linhaDespEst =
        SerializadorLinhaEspelho.desserializar(evDespEst.get(0).getConteudoJson());
    assertThat(linhaDespEst.get(2))
        .isEqualTo("ESTORNO DE " + despesaOrig.getCodigo() + ": COBRANÇA EM DUPLICIDADE");
    // Soma das duas linhas nas colunas D (3), K (10), L (11) e M (12) = ZERO!
    for (int col : List.of(3, 10, 11, 12)) {
      BigDecimal soma =
          new BigDecimal(linhaDespOrig.get(col).toString())
              .add(new BigDecimal(linhaDespEst.get(col).toString()));
      assertThat(soma).isEqualByComparingTo(BigDecimal.ZERO);
    }

    // Entrada original + estorno na aba Entradas somam ZERO na coluna C (2).
    List<EspelhoEvento> evEntOrig = eventos.findByFinIdOrderByIdAsc(entradaOrig.getCodigo());
    List<EspelhoEvento> evEntEst = eventos.findByFinIdOrderByIdAsc(estornoEnt.getCodigo());
    assertThat(evEntOrig).hasSize(1);
    assertThat(evEntEst).hasSize(1);
    List<Object> linhaEntOrig =
        SerializadorLinhaEspelho.desserializar(evEntOrig.get(0).getConteudoJson());
    List<Object> linhaEntEst =
        SerializadorLinhaEspelho.desserializar(evEntEst.get(0).getConteudoJson());
    assertThat(linhaEntEst.get(4))
        .isEqualTo("ESTORNO DE " + entradaOrig.getCodigo() + ": CANCELAMENTO DA RESERVA");
    BigDecimal somaEnt =
        new BigDecimal(linhaEntOrig.get(2).toString())
            .add(new BigDecimal(linhaEntEst.get(2).toString()));
    assertThat(somaEnt).isEqualByComparingTo(BigDecimal.ZERO);

    // Entrada nunca espelhada -> estorno também não gera evento.
    assertThat(eventos.findByFinIdOrderByIdAsc(estornoInterna.getCodigo())).isEmpty();

    // 4) Envia estorno de entrada via EnviadorEspelho -> grava nova linha (sem tocar na original).
    evDespOrig.get(0).marcarSimulado(OffsetDateTime.now(clock));
    evDespEst.get(0).marcarSimulado(OffsetDateTime.now(clock));
    evEntOrig.get(0).marcarSimulado(OffsetDateTime.now(clock));
    eventos.saveAll(List.of(evDespOrig.get(0), evDespEst.get(0), evEntOrig.get(0)));

    RestClient.Builder sheetsBuilder = RestClient.builder();
    MockRestServiceServer sheetsServer = MockRestServiceServer.bindTo(sheetsBuilder).build();
    esperarContratoValido(sheetsServer);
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
                "{\"values\":[[\"Carimbo de data/hora\"],[\"10/09/2026 10:00:00\"]]}",
                MediaType.APPLICATION_JSON));
    sheetsServer
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + PLANILHA_ID
                    + "/values/Entradas%21A3%3AI3?valueInputOption=USER_ENTERED"))
        .andExpect(method(HttpMethod.PUT))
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
        .andRespond(withSuccess(jsonReadBackValido(linhaEntEst), MediaType.APPLICATION_JSON));

    EspelhoProperties props = new EspelhoProperties();
    props.setModo(ModoEspelho.ATIVO);
    props.getPlanilha().setId(PLANILHA_ID);
    props.setSheetsBaseUrl("https://sheets.teste");
    ClienteSheets sheets = new ClienteSheets(sheetsBuilder, props, () -> "token");
    EnviadorEspelho enviador =
        new EnviadorEspelho(
            props,
            eventos,
            sheets,
            null,
            new VerificadorPlanilha(sheets),
            despesas,
            comprovantes,
            armazenamento,
            formatador,
            alertaService,
            txManager,
            clock);
    assertThat(enviador.processarFila()).isEqualTo(1);
    sheetsServer.verify();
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
    List<Object> simulada = new ArrayList<>();
    for (Object v : enviada) {
      if (v instanceof BigDecimal bd) {
        simulada.add(bd.stripTrailingZeros());
      } else {
        simulada.add(v);
      }
    }
    return "{\"values\":[" + SerializadorLinhaEspelho.serializar(simulada) + "]}";
  }
}
