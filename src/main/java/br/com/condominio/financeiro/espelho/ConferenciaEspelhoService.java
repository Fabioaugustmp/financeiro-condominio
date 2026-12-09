package br.com.condominio.financeiro.espelho;

import br.com.condominio.financeiro.despesa.Comprovante;
import br.com.condominio.financeiro.despesa.ComprovanteRepository;
import br.com.condominio.financeiro.despesa.DespesaRepository;
import br.com.condominio.financeiro.entrada.EntradaRepository;
import br.com.condominio.financeiro.entrada.TransferenciaInternaRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Rotina semanal e sob demanda de conferência entre a planilha Google FinRPP e o sistema (FIN-088).
 * Compara cada linha com {@code fin_id} contra o registro atual do sistema, marca divergências no
 * evento para travar o fechamento mensal, lista eventos com problema e detecta linhas digitadas à
 * mão após a data de virada.
 */
@Service
public class ConferenciaEspelhoService {

  private static final DateTimeFormatter DATA_BR = DateTimeFormatter.ofPattern("dd/MM/yyyy");
  private static final List<StatusEspelhoEvento> STATUS_PROBLEMA =
      List.of(
          StatusEspelhoEvento.ERRO, StatusEspelhoEvento.DIVERGENTE, StatusEspelhoEvento.BLOQUEADO);

  private final EspelhoProperties props;
  private final EspelhoEventoRepository eventos;
  private final ClienteSheets sheets;
  private final VerificadorPlanilha verificador;
  private final FormatadorEspelho formatador;
  private final DespesaRepository despesas;
  private final EntradaRepository entradas;
  private final TransferenciaInternaRepository transferencias;
  private final ComprovanteRepository comprovantes;
  private final Clock clock;
  private final AtomicReference<ResultadoConferenciaEspelho> ultima = new AtomicReference<>();

  public ConferenciaEspelhoService(
      EspelhoProperties props,
      EspelhoEventoRepository eventos,
      ClienteSheets sheets,
      VerificadorPlanilha verificador,
      FormatadorEspelho formatador,
      DespesaRepository despesas,
      EntradaRepository entradas,
      TransferenciaInternaRepository transferencias,
      ComprovanteRepository comprovantes,
      Clock clock) {
    this.props = props;
    this.eventos = eventos;
    this.sheets = sheets;
    this.verificador = verificador;
    this.formatador = formatador;
    this.despesas = despesas;
    this.entradas = entradas;
    this.transferencias = transferencias;
    this.comprovantes = comprovantes;
    this.clock = clock;
  }

  @Scheduled(cron = "${espelho.conferencia.cron:0 0 8 * * MON}", zone = "America/Sao_Paulo")
  @Transactional
  public ResultadoConferenciaEspelho conferirAgendado() {
    return conferir();
  }

  @Transactional
  public ResultadoConferenciaEspelho conferir() {
    OffsetDateTime agora = OffsetDateTime.now(clock);
    if (props.getModo() != ModoEspelho.ATIVO) {
      List<EspelhoEvento> problemas =
          eventos.findByStatusInOrderByCriadoEmDescIdDesc(STATUS_PROBLEMA);
      ResultadoConferenciaEspelho res =
          new ResultadoConferenciaEspelho(agora, false, List.of(), List.of(), problemas, List.of());
      ultima.set(res);
      return res;
    }

    String planilhaId = props.getPlanilha().getId();
    VerificadorPlanilha.ResultadoVerificacao verificacao = verificador.verificar(planilhaId);
    if (!verificacao.valido()) {
      List<EspelhoEvento> problemas =
          eventos.findByStatusInOrderByCriadoEmDescIdDesc(STATUS_PROBLEMA);
      ResultadoConferenciaEspelho res =
          new ResultadoConferenciaEspelho(
              agora, true, List.of(), List.of(), problemas, verificacao.problemas());
      ultima.set(res);
      return res;
    }

    List<ResultadoConferenciaEspelho.DivergenciaEspelho> divergencias = new ArrayList<>();
    List<ResultadoConferenciaEspelho.LinhaSemFinId> semFinId = new ArrayList<>();

    for (AbaPlanilha aba : AbaPlanilha.values()) {
      int sheetId = verificacao.sheetId(aba);
      Map<Integer, String> finIdPorLinha = sheets.listarFinIdsNaAba(planilhaId, sheetId);
      List<List<Object>> linhas =
          sheets.lerValores(planilhaId, aba.nome() + "!A2:" + aba.colunaFinal());

      for (int i = 0; i < linhas.size(); i++) {
        int numeroLinha = i + 2;
        List<Object> linhaLida = linhas.get(i);
        if (linhaVazia(linhaLida)) {
          continue;
        }
        String finId = finIdPorLinha.get(numeroLinha);
        if (finId != null) {
          conferirLinhaComFinId(aba, numeroLinha, finId, linhaLida, divergencias);
        } else if (props.getDataVirada() != null) {
          registrarSeAposVirada(aba, numeroLinha, linhaLida, semFinId);
        }
      }
    }

    List<EspelhoEvento> problemas =
        eventos.findByStatusInOrderByCriadoEmDescIdDesc(STATUS_PROBLEMA);
    ResultadoConferenciaEspelho res =
        new ResultadoConferenciaEspelho(
            agora, true, List.copyOf(divergencias), List.copyOf(semFinId), problemas, List.of());
    ultima.set(res);
    return res;
  }

  public Optional<ResultadoConferenciaEspelho> ultimaConferencia() {
    return Optional.ofNullable(ultima.get());
  }

  private void conferirLinhaComFinId(
      AbaPlanilha aba,
      int numeroLinha,
      String finId,
      List<Object> linhaLida,
      List<ResultadoConferenciaEspelho.DivergenciaEspelho> divergencias) {
    List<EspelhoEvento> historico = eventos.findByFinIdOrderByIdAsc(finId);
    if (historico.isEmpty()) {
      divergencias.add(
          new ResultadoConferenciaEspelho.DivergenciaEspelho(
              aba,
              numeroLinha,
              finId,
              List.of("Registro " + finId + " não encontrado na fila do sistema.")));
      return;
    }
    EspelhoEvento ultimoEvento = historico.get(historico.size() - 1);
    List<Object> esperada = montarLinhaEsperadaAtual(aba, ultimoEvento, historico.get(0));
    List<String> diffs = ComparadorLinhaEspelho.diferencas(esperada, linhaLida);
    if (!diffs.isEmpty()) {
      divergencias.add(
          new ResultadoConferenciaEspelho.DivergenciaEspelho(aba, numeroLinha, finId, diffs));
      ultimoEvento.marcarDivergente(
          numeroLinha, "Conferência detectou divergência: " + String.join("; ", diffs));
      eventos.save(ultimoEvento);
    }
  }

  private List<Object> montarLinhaEsperadaAtual(
      AbaPlanilha aba, EspelhoEvento ultimoEvento, EspelhoEvento primeiroEvento) {
    List<Object> original =
        SerializadorLinhaEspelho.desserializar(primeiroEvento.getConteudoJson());
    String carimboOriginal = original.isEmpty() ? "" : String.valueOf(original.get(0));
    OffsetDateTime agora = OffsetDateTime.now(clock);
    Optional<List<Object>> gerada =
        switch (aba) {
          case DESPESAS ->
              despesas
                  .findById(ultimoEvento.getRegistroId())
                  .map(d ->
                      formatador.linhaDespesa(
                          d,
                          agora,
                          linksAtuais(comprovantes.findByDespesaIdOrderByIdAsc(d.getId()))));
          case ENTRADAS ->
              entradas
                  .findById(ultimoEvento.getRegistroId())
                  .map(e ->
                      formatador.linhaEntrada(
                          e,
                          agora,
                          linksAtuais(comprovantes.findByEntradaIdOrderByIdAsc(e.getId()))));
          case FUNDO_RESERVA ->
              transferencias
                  .findById(ultimoEvento.getRegistroId())
                  .map(t ->
                      formatador.linhaFundoReserva(
                          t,
                          agora,
                          linksAtuais(comprovantes.findByTransferenciaIdOrderByIdAsc(t.getId()))));
        };
    List<Object> linha =
        new ArrayList<>(
            gerada.orElseGet(
                () -> SerializadorLinhaEspelho.desserializar(ultimoEvento.getConteudoJson())));
    if (!linha.isEmpty() && !carimboOriginal.isEmpty()) {
      linha.set(0, carimboOriginal);
    }
    return linha;
  }

  private static List<String> linksAtuais(List<Comprovante> lista) {
    List<String> links = new ArrayList<>();
    for (Comprovante c : lista) {
      if (c.getUrlDriveEspelho() != null && !c.getUrlDriveEspelho().isBlank()) {
        links.add(c.getUrlDriveEspelho());
      } else if (c.getUrlExterna() != null && !c.getUrlExterna().isBlank()) {
        links.add(c.getUrlExterna());
      }
    }
    return links;
  }

  private void registrarSeAposVirada(
      AbaPlanilha aba,
      int numeroLinha,
      List<Object> linhaLida,
      List<ResultadoConferenciaEspelho.LinhaSemFinId> semFinId) {
    String carimbo =
        linhaLida.isEmpty() || linhaLida.get(0) == null ? "" : linhaLida.get(0).toString().trim();
    LocalDate dataLinha = extrairDataCarimbo(carimbo);
    if (dataLinha != null && !dataLinha.isBefore(props.getDataVirada())) {
      String resumo =
          linhaLida.size() >= 2 && linhaLida.get(1) != null
              ? linhaLida.get(1).toString().trim()
              : "";
      semFinId.add(
          new ResultadoConferenciaEspelho.LinhaSemFinId(aba, numeroLinha, carimbo, resumo));
    }
  }

  private static LocalDate extrairDataCarimbo(String carimbo) {
    if (carimbo.length() < 10) {
      return null;
    }
    try {
      return LocalDate.parse(carimbo.substring(0, 10), DATA_BR);
    } catch (DateTimeParseException e) {
      return null;
    }
  }

  private static boolean linhaVazia(List<Object> linha) {
    if (linha == null || linha.isEmpty()) {
      return true;
    }
    for (Object c : linha) {
      if (c != null && !c.toString().trim().isEmpty()) {
        return false;
      }
    }
    return true;
  }
}
