package br.com.condominio.financeiro.espelho;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.alerta.AlertaRepository;
import br.com.condominio.financeiro.alerta.AlertaService;
import br.com.condominio.financeiro.armazenamento.ArquivoEnviado;
import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.categoria.CategoriaRepository;
import br.com.condominio.financeiro.cadastro.categoria.GrupoCategoria;
import br.com.condominio.financeiro.cadastro.fornecedor.Fornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorDados;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorRepository;
import br.com.condominio.financeiro.cadastro.fornecedor.SituacaoFornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.TipoFornecedor;
import br.com.condominio.financeiro.config.RelogioConfig;
import br.com.condominio.financeiro.despesa.AnexoComprovante;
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
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;

/**
 * Testes da FIN-083: outbox transacional na tabela {@code espelho_evento}, envio ordenado com
 * conferência de cabeçalhos, busca/gravação de {@code fin_id}, recuperação sem duplicar após queda
 * no meio do envio, conferência por leitura de volta, espera crescente até 5 tentativas com alerta,
 * bloqueio por cabeçalho alterado e modo {@code SIMULACAO} sem nenhuma escrita HTTP.
 */
@Import(UsuarioAtualFixoConfig.class)
class EspelhoOutboxEnviadorTest extends IntegracaoTest {

  private static final byte[] PDF = "%PDF-1.4\n% fin083\n".getBytes(StandardCharsets.US_ASCII);
  private static final String PLANILHA_ID = "planilha-copia-083";

  @Autowired EspelhoOutboxService outbox;
  @Autowired EspelhoEventoRepository eventos;
  @Autowired DespesaService despesaService;
  @Autowired DespesaRepository despesas;
  @Autowired AlertaService alertaService;
  @Autowired AlertaRepository alertas;
  @Autowired FornecedorRepository fornecedores;
  @Autowired CategoriaRepository categorias;
  @Autowired UsuarioRepository usuarios;
  @Autowired UsuarioAtualFixo usuarioAtual;
  @Autowired PlatformTransactionManager txManager;
  @Autowired JdbcTemplate jdbc;

  private final List<Long> despesasCriadas = new ArrayList<>();
  private Usuario lancador;
  private Fornecedor fornecedor;
  private Categoria categoria;

  @BeforeEach
  void preparar() {
    jdbc.execute("DELETE FROM espelho_evento");
    lancador =
        usuarios
            .findByEmail("lanc-083@condominio.com")
            .orElseGet(() ->
                usuarios.save(
                    Usuario.novo("lanc-083@condominio.com", "Lançador 083", Perfil.LANCADOR)));
    usuarioAtual.definir(lancador);
    categoria =
        categorias
            .findByNomeIgnoreCase("Categoria FIN083")
            .orElseGet(() ->
                categorias.save(
                    Categoria.nova("Categoria FIN083", GrupoCategoria.MANUTENCAO, false)));
    fornecedor =
        fornecedores
            .findByNomeIgnoreCase("Fornecedor FIN083 LTDA")
            .orElseGet(() ->
                fornecedores.save(
                    Fornecedor.novo(
                        new FornecedorDados(
                            "Fornecedor FIN083 LTDA",
                            "97458533000153",
                            TipoFornecedor.PJ,
                            categoria.getId(),
                            null,
                            SituacaoFornecedor.ATIVO),
                        categoria,
                        SituacaoFornecedor.ATIVO)));
  }

  @AfterEach
  void limpar() {
    jdbc.execute("DELETE FROM espelho_evento");
    for (Long id : despesasCriadas) {
      jdbc.update("DELETE FROM alerta WHERE despesa_id = ?", id);
      jdbc.update("DELETE FROM comprovante WHERE despesa_id = ?", id);
      jdbc.update("DELETE FROM despesa WHERE id = ?", id);
    }
    despesasCriadas.clear();
    usuarioAtual.limpar();
  }

  @Test
  void eventoOutboxParticipaDaMesmaTransacaoDoNegocio() {
    Despesa despesa = criarDespesa("NF-083-TX");
    TransactionTemplate tx = new TransactionTemplate(txManager);

    // Se a transação de negócio falhar, o evento outbox também sofre rollback.
    assertThatThrownBy(() ->
            tx.executeWithoutResult(status -> {
              outbox.enfileirarDespesa(
                  despesa, OperacaoEspelho.CRIAR, List.of("https://drive.google.com/1"));
              throw new IllegalStateException("falha simulada no negócio");
            }))
        .isInstanceOf(IllegalStateException.class);
    assertThat(eventos.findByFinIdOrderByIdAsc(despesa.getCodigo())).isEmpty();

    // Quando a transação confirma, o evento nasce PENDENTE.
    EspelhoEvento salvo =
        tx.execute(status ->
            outbox.enfileirarDespesa(
                despesa, OperacaoEspelho.CRIAR, List.of("https://drive.google.com/1")));
    assertThat(salvo).isNotNull();
    assertThat(salvo.getStatus()).isEqualTo(StatusEspelhoEvento.PENDENTE);
    assertThat(salvo.getAba()).isEqualTo(AbaPlanilha.DESPESAS);
    assertThat(salvo.getFinId()).isEqualTo(despesa.getCodigo());
  }

  @Test
  void envioAtivoCriaAtualizaConfereLeituraENuncaUsaAppendDeleteOuColunasForaDaFaixa() {
    Despesa despesa = criarDespesa("6.181");
    EspelhoEvento criar =
        outbox.enfileirarDespesa(
            despesa, OperacaoEspelho.CRIAR, List.of("https://drive.google.com/file/d/a/view"));

    List<RequisicaoCapturada> requisicoes = new ArrayList<>();
    RestClient.Builder builder = RestClient.builder();
    MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();

    // 1) Verificação do contrato
    esperarContratoValido(servidor, requisicoes);
    // 2) Busca fin_id -> não existe ainda
    servidor
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + PLANILHA_ID
                    + "/developerMetadata:search"))
        .andExpect(method(HttpMethod.POST))
        .andExpect(req -> registrar(requisicoes, req))
        .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
    // 3) Leitura apenas da coluna A (cabeçalho + 1 linha existente -> próxima = 3)
    servidor
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + PLANILHA_ID
                    + "/values/Despesas%21A%3AA?valueRenderOption=UNFORMATTED_VALUE&dateTimeRenderOption=FORMATTED_STRING"))
        .andExpect(method(HttpMethod.GET))
        .andExpect(req -> registrar(requisicoes, req))
        .andRespond(
            withSuccess(
                "{\"values\":[[\"Carimbo de data/hora\"],[\"01/05/2025 23:20:11\"]]}",
                MediaType.APPLICATION_JSON));
    // 4) values.update no intervalo exato Despesas!A3:P3
    List<Object> linhaEsperada = SerializadorLinhaEspelho.desserializar(criar.getConteudoJson());
    servidor
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + PLANILHA_ID
                    + "/values/Despesas%21A3%3AP3?valueInputOption=USER_ENTERED"))
        .andExpect(method(HttpMethod.PUT))
        .andExpect(req -> registrar(requisicoes, req))
        .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
    // 5) createDeveloperMetadata fin_id na linha 3
    servidor
        .expect(requestTo("https://sheets.teste/v4/spreadsheets/" + PLANILHA_ID + ":batchUpdate"))
        .andExpect(method(HttpMethod.POST))
        .andExpect(req -> registrar(requisicoes, req))
        .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
    // 6) Read-back em Despesas!A3:P3 (apóstrofos removidos e números sem zeros à direita, como o
    // Sheets faz)
    servidor
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + PLANILHA_ID
                    + "/values/Despesas%21A3%3AP3?valueRenderOption=UNFORMATTED_VALUE&dateTimeRenderOption=FORMATTED_STRING"))
        .andExpect(method(HttpMethod.GET))
        .andExpect(req -> registrar(requisicoes, req))
        .andRespond(withSuccess(jsonReadBackValido(linhaEsperada), MediaType.APPLICATION_JSON));

    RelogioMutavel relogio = new RelogioMutavel(Instant.parse("2026-10-15T15:00:00Z"));
    EnviadorEspelho enviador = novoEnviador(builder, ModoEspelho.ATIVO, relogio);

    assertThat(enviador.processarFila()).isEqualTo(1);
    servidor.verify();

    EspelhoEvento enviado = eventos.findById(criar.getId()).orElseThrow();
    assertThat(enviado.getStatus()).isEqualTo(StatusEspelhoEvento.ENVIADO);
    assertThat(enviado.getLinhaPlanilha()).isEqualTo(3);
    assertThat(enviado.getEnviadoEm()).isNotNull();

    // Agora enfileira ATUALIZAR para o mesmo fin_id -> deve encontrar na linha 3 e atualizar sem
    // criar nova linha.
    servidor.reset();
    EspelhoEvento atualizar =
        outbox.enfileirarDespesa(
            despesa,
            OperacaoEspelho.ATUALIZAR,
            List.of(
                "https://drive.google.com/file/d/a/view",
                "https://drive.google.com/file/d/b/view"));
    List<Object> linhaAtualizada =
        SerializadorLinhaEspelho.desserializar(atualizar.getConteudoJson());

    esperarContratoValido(servidor, requisicoes);
    servidor
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + PLANILHA_ID
                    + "/developerMetadata:search"))
        .andExpect(method(HttpMethod.POST))
        .andExpect(req -> registrar(requisicoes, req))
        .andRespond(
            withSuccess(
                jsonMetadataEncontrado(10, 3, despesa.getCodigo()), MediaType.APPLICATION_JSON));
    servidor
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + PLANILHA_ID
                    + "/values/Despesas%21A3%3AP3?valueInputOption=USER_ENTERED"))
        .andExpect(method(HttpMethod.PUT))
        .andExpect(req -> registrar(requisicoes, req))
        .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
    servidor
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + PLANILHA_ID
                    + "/values/Despesas%21A3%3AP3?valueRenderOption=UNFORMATTED_VALUE&dateTimeRenderOption=FORMATTED_STRING"))
        .andExpect(method(HttpMethod.GET))
        .andExpect(req -> registrar(requisicoes, req))
        .andRespond(withSuccess(jsonReadBackValido(linhaAtualizada), MediaType.APPLICATION_JSON));

    assertThat(enviador.processarFila()).isEqualTo(1);
    servidor.verify();

    EspelhoEvento atualizado = eventos.findById(atualizar.getId()).orElseThrow();
    assertThat(atualizado.getStatus()).isEqualTo(StatusEspelhoEvento.ENVIADO);
    assertThat(atualizado.getLinhaPlanilha()).isEqualTo(3);

    // Regras de ouro sobre TODAS as requisições HTTP feitas:
    assertThat(requisicoes).isNotEmpty();
    for (RequisicaoCapturada r : requisicoes) {
      assertThat(r.uri()).doesNotContain("append");
      assertThat(r.corpo()).doesNotContain("deleteDimension").doesNotContain("insertDimension");
      if (r.metodo() == HttpMethod.PUT) {
        assertThat(r.uri()).contains("Despesas%21A3%3AP3");
      }
    }
  }

  @Test
  void quedaNoMeioDoEnvioNaoDuplicaLinhaNoReenvio() {
    Despesa despesa = criarDespesa("NF-083-CRASH");
    EspelhoEvento evento = outbox.enfileirarDespesa(despesa, OperacaoEspelho.CRIAR, List.of());
    List<Object> linhaEsperada = SerializadorLinhaEspelho.desserializar(evento.getConteudoJson());
    String carimbo = linhaEsperada.get(0).toString();

    RestClient.Builder builder = RestClient.builder();
    MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
    RelogioMutavel relogio = new RelogioMutavel(Instant.parse("2026-10-15T15:00:00Z"));
    EnviadorEspelho enviador = novoEnviador(builder, ModoEspelho.ATIVO, relogio);

    // Tentativa 1: values.update grava na linha 4, mas cai com erro 500 ao gravar developer
    // metadata!
    esperarContratoValido(servidor, new ArrayList<>());
    servidor
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + PLANILHA_ID
                    + "/developerMetadata:search"))
        .andExpect(method(HttpMethod.POST))
        .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
    servidor
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + PLANILHA_ID
                    + "/values/Despesas%21A%3AA?valueRenderOption=UNFORMATTED_VALUE&dateTimeRenderOption=FORMATTED_STRING"))
        .andExpect(method(HttpMethod.GET))
        .andRespond(
            withSuccess(
                "{\"values\":[[\"Carimbo de data/hora\"],[\"01/05/2025 10:00:00\"],[\"02/05/2025 10:00:00\"]]}",
                MediaType.APPLICATION_JSON));
    servidor
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + PLANILHA_ID
                    + "/values/Despesas%21A4%3AP4?valueInputOption=USER_ENTERED"))
        .andExpect(method(HttpMethod.PUT))
        .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
    servidor
        .expect(requestTo("https://sheets.teste/v4/spreadsheets/" + PLANILHA_ID + ":batchUpdate"))
        .andExpect(method(HttpMethod.POST))
        .andRespond(withServerError());

    assertThat(enviador.processarFila()).isEqualTo(1);
    servidor.verify();

    EspelhoEvento aposQueda = eventos.findById(evento.getId()).orElseThrow();
    assertThat(aposQueda.getStatus()).isEqualTo(StatusEspelhoEvento.PENDENTE);
    assertThat(aposQueda.getTentativas()).isEqualTo(1);
    assertThat(aposQueda.getProximaTentativaEm()).isAfter(OffsetDateTime.now(relogio));

    // Avança o relógio 2 minutos para liberar o reenvio.
    relogio.avancarMinutos(2);
    servidor.reset();

    // Tentativa 2: metadata ainda não existe, mas coluna A já tem o carimbo na linha 4 -> reutiliza
    // linha 4 (NÃO cria linha 5!).
    esperarContratoValido(servidor, new ArrayList<>());
    servidor
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + PLANILHA_ID
                    + "/developerMetadata:search"))
        .andExpect(method(HttpMethod.POST))
        .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
    servidor
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + PLANILHA_ID
                    + "/values/Despesas%21A%3AA?valueRenderOption=UNFORMATTED_VALUE&dateTimeRenderOption=FORMATTED_STRING"))
        .andExpect(method(HttpMethod.GET))
        .andRespond(
            withSuccess(
                "{\"values\":[[\"Carimbo de data/hora\"],[\"01/05/2025 10:00:00\"],[\"02/05/2025 10:00:00\"],[\""
                    + carimbo
                    + "\"]]}",
                MediaType.APPLICATION_JSON));
    servidor
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + PLANILHA_ID
                    + "/values/Despesas%21A4%3AP4?valueRenderOption=UNFORMATTED_VALUE&dateTimeRenderOption=FORMATTED_STRING"))
        .andExpect(method(HttpMethod.GET))
        .andRespond(withSuccess(jsonReadBackValido(linhaEsperada), MediaType.APPLICATION_JSON));
    servidor
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + PLANILHA_ID
                    + "/values/Despesas%21A4%3AP4?valueInputOption=USER_ENTERED"))
        .andExpect(method(HttpMethod.PUT))
        .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
    servidor
        .expect(requestTo("https://sheets.teste/v4/spreadsheets/" + PLANILHA_ID + ":batchUpdate"))
        .andExpect(method(HttpMethod.POST))
        .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
    servidor
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + PLANILHA_ID
                    + "/values/Despesas%21A4%3AP4?valueRenderOption=UNFORMATTED_VALUE&dateTimeRenderOption=FORMATTED_STRING"))
        .andExpect(method(HttpMethod.GET))
        .andRespond(withSuccess(jsonReadBackValido(linhaEsperada), MediaType.APPLICATION_JSON));

    assertThat(enviador.processarFila()).isEqualTo(1);
    servidor.verify();

    EspelhoEvento recuperado = eventos.findById(evento.getId()).orElseThrow();
    assertThat(recuperado.getStatus()).isEqualTo(StatusEspelhoEvento.ENVIADO);
    assertThat(recuperado.getLinhaPlanilha()).isEqualTo(4);
  }

  @Test
  void divergenciaNaLeituraDeVoltaMarcaDivergenteEGeraAlerta() {
    Despesa despesa = criarDespesa("NF-083-DIV");
    EspelhoEvento evento = outbox.enfileirarDespesa(despesa, OperacaoEspelho.CRIAR, List.of());

    RestClient.Builder builder = RestClient.builder();
    MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
    RelogioMutavel relogio = new RelogioMutavel(Instant.parse("2026-10-15T15:00:00Z"));
    EnviadorEspelho enviador = novoEnviador(builder, ModoEspelho.ATIVO, relogio);

    esperarContratoValido(servidor, new ArrayList<>());
    servidor
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + PLANILHA_ID
                    + "/developerMetadata:search"))
        .andExpect(method(HttpMethod.POST))
        .andRespond(
            withSuccess(
                jsonMetadataEncontrado(10, 5, despesa.getCodigo()), MediaType.APPLICATION_JSON));
    servidor
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + PLANILHA_ID
                    + "/values/Despesas%21A5%3AP5?valueInputOption=USER_ENTERED"))
        .andExpect(method(HttpMethod.PUT))
        .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
    // Leitura de volta retorna valor diferente na coluna D!
    List<Object> linhaAlterada =
        new ArrayList<>(SerializadorLinhaEspelho.desserializar(evento.getConteudoJson()));
    linhaAlterada.set(3, new BigDecimal("9999.99"));
    servidor
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + PLANILHA_ID
                    + "/values/Despesas%21A5%3AP5?valueRenderOption=UNFORMATTED_VALUE&dateTimeRenderOption=FORMATTED_STRING"))
        .andExpect(method(HttpMethod.GET))
        .andRespond(withSuccess(jsonReadBackValido(linhaAlterada), MediaType.APPLICATION_JSON));

    assertThat(enviador.processarFila()).isEqualTo(1);
    servidor.verify();

    EspelhoEvento divergente = eventos.findById(evento.getId()).orElseThrow();
    assertThat(divergente.getStatus()).isEqualTo(StatusEspelhoEvento.DIVERGENTE);
    assertThat(divergente.getLinhaPlanilha()).isEqualTo(5);
    assertThat(divergente.getUltimoErro()).contains("Coluna D");
    assertThat(alertas.findDetalhadosPorDespesa(despesa.getId()))
        .anyMatch(a -> EnviadorEspelho.REGRA_ALERTA_ESPELHO.equals(a.getRegra()));
  }

  @Test
  void cabecalhoAlteradoBloqueiaSemFazerNenhumaEscrita() {
    Despesa despesa = criarDespesa("NF-083-BLOQ");
    EspelhoEvento evento = outbox.enfileirarDespesa(despesa, OperacaoEspelho.CRIAR, List.of());

    RestClient.Builder builder = RestClient.builder();
    MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
    RelogioMutavel relogio = new RelogioMutavel(Instant.parse("2026-10-15T15:00:00Z"));
    EnviadorEspelho enviador = novoEnviador(builder, ModoEspelho.ATIVO, relogio);

    // Planilha devolve cabeçalho alterado na aba Despesas.
    List<String> cabAlterado = new ArrayList<>(ContratoPlanilha.CABECALHOS_DESPESAS);
    cabAlterado.set(1, "Fornecedor Renomeado");
    esperarContrato(servidor, cabAlterado, new ArrayList<>());

    assertThat(enviador.processarFila()).isEqualTo(1);
    servidor.verify();

    EspelhoEvento bloqueado = eventos.findById(evento.getId()).orElseThrow();
    assertThat(bloqueado.getStatus()).isEqualTo(StatusEspelhoEvento.BLOQUEADO);
    assertThat(bloqueado.getUltimoErro()).contains("Fornecedor Renomeado");
    assertThat(alertas.findDetalhadosPorDespesa(despesa.getId()))
        .anyMatch(a -> EnviadorEspelho.REGRA_ALERTA_ESPELHO.equals(a.getRegra()));
  }

  @Test
  void cincoFalhasComEsperaCrescenteMarcamErroEGeramAlerta() {
    Despesa despesa = criarDespesa("NF-083-ERR");
    EspelhoEvento evento = outbox.enfileirarDespesa(despesa, OperacaoEspelho.CRIAR, List.of());

    RestClient.Builder builder = RestClient.builder();
    MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
    RelogioMutavel relogio = new RelogioMutavel(Instant.parse("2026-10-15T15:00:00Z"));
    EnviadorEspelho enviador = novoEnviador(builder, ModoEspelho.ATIVO, relogio);

    long[] esperasEsperadasMinutos = {1, 2, 4, 8};
    for (int tentativa = 1; tentativa <= 5; tentativa++) {
      servidor.reset();
      servidor
          .expect(
              requestTo(
                  "https://sheets.teste/v4/spreadsheets/"
                      + PLANILHA_ID
                      + "?fields=properties(title,locale),sheets(properties(sheetId,title))"))
          .andExpect(method(HttpMethod.GET))
          .andRespond(withServerError());

      assertThat(enviador.processarFila()).isEqualTo(1);
      servidor.verify();

      EspelhoEvento atual = eventos.findById(evento.getId()).orElseThrow();
      assertThat(atual.getTentativas()).isEqualTo(tentativa);
      if (tentativa < 5) {
        assertThat(atual.getStatus()).isEqualTo(StatusEspelhoEvento.PENDENTE);
        // Antes da próxima tentativa, processarFila não faz nada (sem chamar HTTP).
        servidor.reset();
        assertThat(enviador.processarFila()).isZero();
        servidor.verify();
        relogio.avancarMinutos(esperasEsperadasMinutos[tentativa - 1]);
      } else {
        assertThat(atual.getStatus()).isEqualTo(StatusEspelhoEvento.ERRO);
      }
    }

    assertThat(alertas.findDetalhadosPorDespesa(despesa.getId()))
        .anyMatch(a -> EnviadorEspelho.REGRA_ALERTA_ESPELHO.equals(a.getRegra()));
  }

  @Test
  void modosDesligadoESimulacaoNaoFazemNenhumaEscritaHttp() {
    Despesa despesa = criarDespesa("NF-083-SIM");
    EspelhoEvento evento = outbox.enfileirarDespesa(despesa, OperacaoEspelho.CRIAR, List.of());

    RestClient.Builder builder = RestClient.builder();
    MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
    RelogioMutavel relogio = new RelogioMutavel(Instant.parse("2026-10-15T15:00:00Z"));

    // Modo DESLIGADO: zero chamadas HTTP, evento continua PENDENTE.
    EnviadorEspelho desligado = novoEnviador(builder, ModoEspelho.DESLIGADO, relogio);
    assertThat(desligado.processarFila()).isZero();
    servidor.verify();
    assertThat(eventos.findById(evento.getId()).orElseThrow().getStatus())
        .isEqualTo(StatusEspelhoEvento.PENDENTE);

    // Modo SIMULACAO: zero chamadas HTTP, registra simulação e marca concluído sem linha na
    // planilha.
    EnviadorEspelho simulacao = novoEnviador(builder, ModoEspelho.SIMULACAO, relogio);
    assertThat(simulacao.processarFila()).isEqualTo(1);
    servidor.verify();
    EspelhoEvento simulado = eventos.findById(evento.getId()).orElseThrow();
    assertThat(simulado.getStatus()).isEqualTo(StatusEspelhoEvento.ENVIADO);
    assertThat(simulado.getLinhaPlanilha()).isNull();
    assertThat(simulado.getUltimoErro()).contains("Simulação");
  }

  @Test
  void serializadorPreservaBigDecimalNegativosEEscapesDeTexto() {
    List<Object> original =
        List.of(
            "15/10/2026 12:00:00",
            "ITEM \"ESPECIAL\" \\ A",
            new BigDecimal("-2627.47"),
            "'02/06",
            "");
    String json = SerializadorLinhaEspelho.serializar(original);
    assertThat(json).contains(",-2627.47,").contains("\\\"ESPECIAL\\\"");
    List<Object> lido = SerializadorLinhaEspelho.desserializar(json);
    assertThat(lido).containsExactlyElementsOf(original);
  }

  private Despesa criarDespesa(String nf) {
    Despesa d =
        despesaService.lancar(
            new DespesaDados(
                fornecedor.getId(),
                categoria.getId(),
                null,
                "Serviço manutenção espelho " + nf,
                LocalDate.of(2026, 10, 1),
                nf,
                LocalDate.of(2026, 10, 2),
                2,
                6,
                LocalDate.of(2026, 10, 15),
                LocalDate.of(2026, 10, 14),
                FormaPagamento.PIX,
                null,
                OrigemRecurso.PREVISAO_ORCAMENTARIA,
                new BigDecimal("2627.47"),
                new BigDecimal("100.00"),
                BigDecimal.ZERO,
                TipoGasto.FIXO,
                null,
                List.of(
                    new AnexoComprovante(
                        TipoComprovante.NF, new ArquivoEnviado("nf.pdf", PDF), null))));
    despesasCriadas.add(d.getId());
    return d;
  }

  private EnviadorEspelho novoEnviador(
      RestClient.Builder builder, ModoEspelho modo, Clock relogio) {
    EspelhoProperties props = new EspelhoProperties();
    props.setModo(modo);
    props.getPlanilha().setId(PLANILHA_ID);
    props.setSheetsBaseUrl("https://sheets.teste");
    ClienteSheets sheets = new ClienteSheets(builder, props, () -> "token-teste");
    VerificadorPlanilha verificador = new VerificadorPlanilha(sheets);
    return new EnviadorEspelho(
        props, eventos, sheets, verificador, despesas, alertaService, txManager, relogio);
  }

  private static void esperarContratoValido(
      MockRestServiceServer servidor, List<RequisicaoCapturada> requisicoes) {
    esperarContrato(servidor, ContratoPlanilha.CABECALHOS_DESPESAS, requisicoes);
  }

  private static void esperarContrato(
      MockRestServiceServer servidor,
      List<String> cabecalhosDespesas,
      List<RequisicaoCapturada> requisicoes) {
    servidor
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + PLANILHA_ID
                    + "?fields=properties(title,locale),sheets(properties(sheetId,title))"))
        .andExpect(method(HttpMethod.GET))
        .andExpect(req -> registrar(requisicoes, req))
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
        .andExpect(req -> registrar(requisicoes, req))
        .andRespond(
            withSuccess(
                "{\"values\":[" + SerializadorLinhaEspelho.serializar(cabecalhosDespesas) + "]}",
                MediaType.APPLICATION_JSON));
    servidor
        .expect(
            requestTo(
                "https://sheets.teste/v4/spreadsheets/"
                    + PLANILHA_ID
                    + "/values/Entradas%21A1%3AI1?valueRenderOption=UNFORMATTED_VALUE&dateTimeRenderOption=FORMATTED_STRING"))
        .andExpect(method(HttpMethod.GET))
        .andExpect(req -> registrar(requisicoes, req))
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
        .andExpect(req -> registrar(requisicoes, req))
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
    // Remove células vazias à direita, como a API do Google Sheets faz.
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

  private static void registrar(
      List<RequisicaoCapturada> lista, org.springframework.http.client.ClientHttpRequest req) {
    String corpo = "";
    if (req instanceof org.springframework.mock.http.client.MockClientHttpRequest mock) {
      corpo = mock.getBodyAsString();
    }
    lista.add(new RequisicaoCapturada(req.getMethod(), req.getURI().toString(), corpo));
  }

  record RequisicaoCapturada(HttpMethod metodo, String uri, String corpo) {}

  static final class RelogioMutavel extends Clock {
    private final AtomicReference<Instant> agora;

    RelogioMutavel(Instant inicial) {
      this.agora = new AtomicReference<>(inicial);
    }

    void avancarMinutos(long minutos) {
      agora.updateAndGet(i -> i.plusSeconds(minutos * 60));
    }

    @Override
    public ZoneId getZone() {
      return RelogioConfig.FUSO;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return agora.get();
    }
  }
}
