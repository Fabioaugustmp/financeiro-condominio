package br.com.condominio.financeiro.espelho;

import static br.com.condominio.financeiro.config.RelogioConfig.FUSO;

import br.com.condominio.financeiro.comum.RegistroNaoEncontradoException;
import br.com.condominio.financeiro.usuario.Acao;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Serviço de consulta e ações operacionais da tela do espelho (FINANCEIRO; FIN-089). */
@Service
public class EspelhoPainelService {

  private static final List<StatusEspelhoEvento> STATUS_ERRO =
      List.of(
          StatusEspelhoEvento.ERRO, StatusEspelhoEvento.DIVERGENTE, StatusEspelhoEvento.BLOQUEADO);

  private final EspelhoProperties props;
  private final EspelhoEventoRepository eventos;
  private final EnviadorEspelho enviador;
  private final ConferenciaEspelhoService conferenciaService;
  private final VerificadorPerfil verificador;
  private final Clock clock;

  public EspelhoPainelService(
      EspelhoProperties props,
      EspelhoEventoRepository eventos,
      EnviadorEspelho enviador,
      ConferenciaEspelhoService conferenciaService,
      VerificadorPerfil verificador,
      Clock clock) {
    this.props = props;
    this.eventos = eventos;
    this.enviador = enviador;
    this.conferenciaService = conferenciaService;
    this.verificador = verificador;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public PainelEspelho painel() {
    verificador.exigirAcao(Acao.EDITAR_CADASTROS);
    List<EspelhoEvento> todos = eventos.findAllByOrderByCriadoEmDescIdDesc();
    LocalDate hoje = LocalDate.now(clock);

    long enviadosHoje =
        todos.stream()
            .filter(e ->
                e.getStatus() == StatusEspelhoEvento.ENVIADO
                    && e.getEnviadoEm() != null
                    && e.getEnviadoEm().atZoneSameInstant(FUSO).toLocalDate().equals(hoje))
            .count();
    long naFila = todos.stream().filter(e -> e.getStatus() == StatusEspelhoEvento.PENDENTE).count();
    long comErro = todos.stream().filter(e -> STATUS_ERRO.contains(e.getStatus())).count();

    String planilhaId = props.getPlanilha().getId();
    String urlPlanilha =
        planilhaId == null || planilhaId.isBlank()
            ? null
            : "https://docs.google.com/spreadsheets/d/" + planilhaId;

    return new PainelEspelho(
        props.getModo(),
        planilhaId,
        urlPlanilha,
        enviadosHoje,
        naFila,
        comErro,
        todos,
        conferenciaService.ultimaConferencia().orElse(null));
  }

  /** Recoloca o evento na fila e dispara o envio imediato (FIN-089). */
  @Transactional
  public EspelhoEvento reenviar(Long eventoId) {
    verificador.exigirAcao(Acao.EDITAR_CADASTROS);
    EspelhoEvento evento =
        eventos
            .findById(eventoId)
            .orElseThrow(
                () -> new RegistroNaoEncontradoException("Evento do espelho não encontrado."));
    evento.reagendarReenvio();
    eventos.saveAndFlush(evento);
    enviador.processarFila();
    return eventos.findById(eventoId).orElseThrow();
  }

  @Transactional
  public ResultadoConferenciaEspelho conferirAgora() {
    verificador.exigirAcao(Acao.EDITAR_CADASTROS);
    return conferenciaService.conferir();
  }

  /** Contagem de eventos em ERRO, DIVERGENTE ou BLOQUEADO para o aviso na tela Início. */
  @Transactional(readOnly = true)
  public long contarEventosComErro() {
    return eventos.countByStatusIn(STATUS_ERRO);
  }
}
