package br.com.condominio.financeiro.espelho;

import br.com.condominio.financeiro.alerta.AlertaService;
import br.com.condominio.financeiro.armazenamento.ArmazenamentoArquivos;
import br.com.condominio.financeiro.despesa.Comprovante;
import br.com.condominio.financeiro.despesa.ComprovanteRepository;
import br.com.condominio.financeiro.despesa.DespesaRepository;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Processador agendado da fila outbox do espelho (FIN-083). Roda a cada minuto, processando um
 * evento por vez em ordem cronológica e cumprindo todas as regras de ouro de {@code
 * docs/ESPELHO_PLANILHA.md}.
 */
@Component
public class EnviadorEspelho {

  public static final int MAX_TENTATIVAS = 5;
  public static final String REGRA_ALERTA_ESPELHO = "ESPELHO";

  private static final Logger LOG = LoggerFactory.getLogger(EnviadorEspelho.class);

  private final EspelhoProperties props;
  private final EspelhoEventoRepository eventos;
  private final ClienteSheets sheets;
  private final ClienteDrive drive;
  private final VerificadorPlanilha verificador;
  private final DespesaRepository despesas;
  private final ComprovanteRepository comprovantes;
  private final ArmazenamentoArquivos armazenamento;
  private final FormatadorEspelho formatador;
  private final AlertaService alertaService;
  private final TransactionTemplate tx;
  private final Clock clock;

  @Autowired
  public EnviadorEspelho(
      EspelhoProperties props,
      EspelhoEventoRepository eventos,
      ClienteSheets sheets,
      ClienteDrive drive,
      VerificadorPlanilha verificador,
      DespesaRepository despesas,
      ComprovanteRepository comprovantes,
      ArmazenamentoArquivos armazenamento,
      FormatadorEspelho formatador,
      AlertaService alertaService,
      PlatformTransactionManager txManager,
      Clock clock) {
    this.props = props;
    this.eventos = eventos;
    this.sheets = sheets;
    this.drive = drive;
    this.verificador = verificador;
    this.despesas = despesas;
    this.comprovantes = comprovantes;
    this.armazenamento = armazenamento;
    this.formatador = formatador;
    this.alertaService = alertaService;
    this.tx = new TransactionTemplate(txManager);
    this.clock = clock;
  }

  /**
   * Construtor enxuto sem sincronização de Drive (usado em testes isolados do protocolo Sheets).
   */
  EnviadorEspelho(
      EspelhoProperties props,
      EspelhoEventoRepository eventos,
      ClienteSheets sheets,
      VerificadorPlanilha verificador,
      DespesaRepository despesas,
      AlertaService alertaService,
      PlatformTransactionManager txManager,
      Clock clock) {
    this(
        props,
        eventos,
        sheets,
        null,
        verificador,
        despesas,
        null,
        null,
        null,
        alertaService,
        txManager,
        clock);
  }

  @Scheduled(fixedDelayString = "${espelho.enviador.intervalo-ms:60000}")
  public void agendarProcessamento() {
    processarFila();
  }

  /**
   * Processa os eventos pendentes prontos para envio, um por vez e em ordem. Devolve a quantidade
   * de eventos tratados nesta rodada.
   */
  public int processarFila() {
    ModoEspelho modo = props.getModo();
    if (modo == ModoEspelho.DESLIGADO) {
      return 0;
    }

    OffsetDateTime agora = OffsetDateTime.now(clock);
    List<EspelhoEvento> prontos = eventos.findProntosParaEnvio(StatusEspelhoEvento.PENDENTE, agora);
    if (prontos.isEmpty()) {
      return 0;
    }

    if (modo == ModoEspelho.SIMULACAO) {
      return processarSimulacao(prontos);
    }

    return processarAtivo(prontos);
  }

  private int processarSimulacao(List<EspelhoEvento> prontos) {
    int total = 0;
    for (EspelhoEvento evento : prontos) {
      List<Object> linha = SerializadorLinhaEspelho.desserializar(evento.getConteudoJson());
      ContratoPlanilha.validarLarguraLinha(evento.getAba(), linha);
      LOG.info(
          "[ESPELHO SIMULACAO] aba={} operacao={} fin_id={} conteudo={}",
          evento.getAba().nome(),
          evento.getOperacao(),
          evento.getFinId(),
          evento.getConteudoJson());
      OffsetDateTime momento = OffsetDateTime.now(clock);
      tx.executeWithoutResult(status -> {
        EspelhoEvento gerenciado = eventos.findById(evento.getId()).orElseThrow();
        gerenciado.marcarSimulado(momento);
      });
      total++;
    }
    return total;
  }

  private int processarAtivo(List<EspelhoEvento> prontos) {
    String planilhaId = props.getPlanilha().getId();
    VerificadorPlanilha.ResultadoVerificacao verificacao;
    try {
      verificacao = verificador.verificar(planilhaId);
    } catch (RuntimeException e) {
      LOG.warn("Falha ao verificar contrato da planilha antes do envio: {}", e.getMessage());
      registrarFalhaNoPrimeiro(prontos.get(0), e);
      return 1;
    }

    if (!verificacao.valido()) {
      String motivo =
          "Contrato da planilha divergente: " + String.join("; ", verificacao.problemas());
      LOG.error("Espelho bloqueado: {}", motivo);
      for (EspelhoEvento evento : prontos) {
        tx.executeWithoutResult(status -> {
          EspelhoEvento gerenciado = eventos.findById(evento.getId()).orElseThrow();
          gerenciado.marcarBloqueado(motivo);
          registrarAlertaSeDespesa(gerenciado, motivo);
        });
      }
      return prontos.size();
    }

    int processados = 0;
    for (EspelhoEvento evento : prontos) {
      boolean continuar = enviarUmEvento(planilhaId, verificacao, evento);
      processados++;
      if (!continuar) {
        break;
      }
    }
    return processados;
  }

  private boolean enviarUmEvento(
      String planilhaId,
      VerificadorPlanilha.ResultadoVerificacao verificacao,
      EspelhoEvento evento) {
    try {
      AbaPlanilha aba = evento.getAba();
      List<Object> linhaEsperada =
          new ArrayList<>(SerializadorLinhaEspelho.desserializar(evento.getConteudoJson()));
      ContratoPlanilha.validarLarguraLinha(aba, linhaEsperada);
      sincronizarComprovantesNoDrive(evento, linhaEsperada);
      int sheetId = verificacao.sheetId(aba);

      Optional<Integer> linhaExistente =
          sheets.buscarLinhaPorFinId(planilhaId, sheetId, evento.getFinId());
      int linhaAlvo;
      boolean precisaCriarMetadata;
      if (linhaExistente.isPresent()) {
        linhaAlvo = linhaExistente.get();
        precisaCriarMetadata = false;
      } else {
        linhaAlvo = calcularLinhaDestinoSemDuplicar(planilhaId, aba, linhaEsperada);
        precisaCriarMetadata = true;
      }

      String intervalo = aba.intervaloLinha(linhaAlvo);
      sheets.atualizarIntervalo(planilhaId, intervalo, List.of(linhaEsperada));
      if (precisaCriarMetadata) {
        sheets.gravarFinIdNaLinha(planilhaId, sheetId, linhaAlvo, evento.getFinId());
      }

      // Conferência obrigatória após a escrita (regra 6).
      List<List<Object>> lido = sheets.lerValores(planilhaId, intervalo);
      List<Object> linhaLida = lido.isEmpty() ? List.of() : lido.get(0);
      List<String> diferencas = ComparadorLinhaEspelho.diferencas(linhaEsperada, linhaLida);

      OffsetDateTime agora = OffsetDateTime.now(clock);
      tx.executeWithoutResult(status -> {
        EspelhoEvento gerenciado = eventos.findById(evento.getId()).orElseThrow();
        if (diferencas.isEmpty()) {
          gerenciado.marcarEnviado(linhaAlvo, agora);
        } else {
          String motivo =
              "Divergência na leitura de conferência da linha "
                  + linhaAlvo
                  + ": "
                  + String.join("; ", diferencas);
          gerenciado.marcarDivergente(linhaAlvo, motivo);
          registrarAlertaSeDespesa(gerenciado, motivo);
        }
      });
      return true;
    } catch (RuntimeException e) {
      LOG.warn(
          "Falha ao enviar evento {} ({} {}): {}",
          evento.getId(),
          evento.getAba().nome(),
          evento.getFinId(),
          e.getMessage());
      registrarFalhaNoPrimeiro(evento, e);
      return false;
    }
  }

  /**
   * Calcula a próxima linha vazia lendo apenas a coluna A. Se a última linha já gravada tem o mesmo
   * carimbo e recebedor/pagante da linha que estamos tentando gravar (sinal de queda entre {@code
   * values.update} e {@code createDeveloperMetadata}), reutiliza essa linha para não duplicar.
   */
  private int calcularLinhaDestinoSemDuplicar(
      String planilhaId, AbaPlanilha aba, List<Object> linhaEsperada) {
    List<List<Object>> colunaA = sheets.lerValores(planilhaId, aba.intervaloColunaA());
    int ultimaPreenchida = ultimaLinhaPreenchida(colunaA);
    if (ultimaPreenchida >= 2 && !linhaEsperada.isEmpty()) {
      String carimboUltima = textoCelula(colunaA.get(ultimaPreenchida - 1));
      String carimboEsperado = String.valueOf(linhaEsperada.get(0)).trim();
      if (carimboEsperado.equals(carimboUltima)) {
        List<List<Object>> ultimaLinha =
            sheets.lerValores(planilhaId, aba.intervaloLinha(ultimaPreenchida));
        if (!ultimaLinha.isEmpty()
            && ultimaLinha.get(0).size() >= 2
            && String.valueOf(linhaEsperada.get(1))
                .trim()
                .equals(String.valueOf(ultimaLinha.get(0).get(1)).trim())) {
          return ultimaPreenchida;
        }
      }
    }
    return ultimaPreenchida + 1;
  }

  private static int ultimaLinhaPreenchida(List<List<Object>> colunaA) {
    int ultima = 1; // Linha 1 é sempre o cabeçalho.
    for (int i = 0; i < colunaA.size(); i++) {
      String texto = textoCelula(colunaA.get(i));
      if (!texto.isEmpty()) {
        ultima = i + 1;
      }
    }
    return ultima;
  }

  private static String textoCelula(List<Object> linha) {
    if (linha == null || linha.isEmpty() || linha.get(0) == null) {
      return "";
    }
    return linha.get(0).toString().trim();
  }

  private void registrarFalhaNoPrimeiro(EspelhoEvento evento, RuntimeException erro) {
    OffsetDateTime agora = OffsetDateTime.now(clock);
    tx.executeWithoutResult(status -> {
      EspelhoEvento gerenciado = eventos.findById(evento.getId()).orElseThrow();
      boolean esgotou = gerenciado.registrarFalha(erro.getMessage(), agora, MAX_TENTATIVAS);
      if (esgotou) {
        registrarAlertaSeDespesa(
            gerenciado,
            "Falha definitiva ao espelhar "
                + gerenciado.getFinId()
                + " após "
                + MAX_TENTATIVAS
                + " tentativas: "
                + gerenciado.getUltimoErro());
      }
    });
  }

  private void registrarAlertaSeDespesa(EspelhoEvento evento, String mensagem) {
    if ("DESPESA".equals(evento.getTipoRegistro())) {
      despesas
          .findById(evento.getRegistroId())
          .ifPresent(d -> alertaService.registrarSeNovo(d, REGRA_ALERTA_ESPELHO, mensagem));
    }
  }

  /**
   * Envia para a pasta do sistema no Google Drive qualquer comprovante interno do registro que
   * ainda não tenha {@code url_drive_espelho} e atualiza a coluna de comprovantes antes de gravar
   * no Sheets (Despesas col P = 15, Entradas col H = 7; FIN-084, FIN-085).
   */
  private void sincronizarComprovantesNoDrive(EspelhoEvento evento, List<Object> linhaEsperada) {
    if (drive == null || comprovantes == null || armazenamento == null || formatador == null) {
      return;
    }
    List<Comprovante> lista;
    int colunaComprovantes;
    if ("DESPESA".equals(evento.getTipoRegistro()) && evento.getAba() == AbaPlanilha.DESPESAS) {
      lista = comprovantes.findByDespesaIdOrderByIdAsc(evento.getRegistroId());
      colunaComprovantes = 15;
    } else if ("ENTRADA".equals(evento.getTipoRegistro())
        && evento.getAba() == AbaPlanilha.ENTRADAS) {
      lista = comprovantes.findByEntradaIdOrderByIdAsc(evento.getRegistroId());
      colunaComprovantes = 7;
    } else if ("TRANSFERENCIA".equals(evento.getTipoRegistro())
        && evento.getAba() == AbaPlanilha.FUNDO_RESERVA) {
      lista = comprovantes.findByTransferenciaIdOrderByIdAsc(evento.getRegistroId());
      colunaComprovantes = 8;
    } else {
      return;
    }
    if (lista.isEmpty()) {
      return;
    }
    String pastaId = null;
    List<String> links = new ArrayList<>();
    for (Comprovante comp : lista) {
      String link = comp.getUrlDriveEspelho();
      if ((link == null || link.isBlank())
          && comp.getArquivoChave() != null
          && !comp.getArquivoChave().isBlank()) {
        if (pastaId == null) {
          pastaId = drive.garantirPasta(props.getPastaComprovantes());
        }
        byte[] conteudo = armazenamento.abrir(comp.getArquivoChave());
        String nomeNoDrive =
            evento.getFinId()
                + "-"
                + comp.getTipo().name()
                + "-"
                + (comp.getArquivoNome() == null ? comp.getId() : comp.getArquivoNome());
        link = drive.enviarArquivo(pastaId, nomeNoDrive, comp.getArquivoTipo(), conteudo);
        final Long compId = comp.getId();
        final String linkSalvo = link;
        tx.executeWithoutResult(status ->
            comprovantes
                .findById(compId)
                .ifPresent(gerenciado -> gerenciado.registrarUrlDriveEspelho(linkSalvo)));
      }
      if (link != null && !link.isBlank()) {
        links.add(link);
      } else if (comp.getUrlExterna() != null && !comp.getUrlExterna().isBlank()) {
        links.add(comp.getUrlExterna());
      }
    }
    if (!links.isEmpty()) {
      linhaEsperada.set(colunaComprovantes, formatador.comprovantes(links));
    }
  }
}
