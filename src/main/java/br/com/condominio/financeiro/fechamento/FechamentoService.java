package br.com.condominio.financeiro.fechamento;

import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.notificacao.NotificacaoFechamentoService;
import br.com.condominio.financeiro.usuario.Acao;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtual;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Orquestra o fechamento mensal ({@code FINANCEIRO}) e a assinatura ({@code REVISOR}) do mês
 * (FIN-056). Não existe reabertura; correções em mês fechado viram estorno no mês aberto.
 */
@Service
public class FechamentoService {

  private final FechamentoRepository fechamentos;
  private final ChecklistFechamentoService checklistService;
  private final NotificacaoFechamentoService notificacao;
  private final UsuarioRepository usuarios;
  private final UsuarioAtual usuarioAtual;
  private final VerificadorPerfil verificador;
  private final Clock clock;

  public FechamentoService(
      FechamentoRepository fechamentos,
      ChecklistFechamentoService checklistService,
      NotificacaoFechamentoService notificacao,
      UsuarioRepository usuarios,
      UsuarioAtual usuarioAtual,
      VerificadorPerfil verificador,
      Clock clock) {
    this.fechamentos = fechamentos;
    this.checklistService = checklistService;
    this.notificacao = notificacao;
    this.usuarios = usuarios;
    this.usuarioAtual = usuarioAtual;
    this.verificador = verificador;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public boolean mesEstaFechado(LocalDate dataOuCompetencia) {
    if (dataOuCompetencia == null) {
      return false;
    }
    return fechamentos.existsByMes(dataOuCompetencia.withDayOfMonth(1));
  }

  @Transactional(readOnly = true)
  public Optional<Fechamento> buscarPorMes(YearMonth mes) {
    verificador.exigirAcao(Acao.VISUALIZAR);
    return fechamentos.findDetalhadoPorMes(mes.atDay(1));
  }

  @Transactional(readOnly = true)
  public List<Fechamento> listarTodos() {
    verificador.exigirAcao(Acao.VISUALIZAR);
    return fechamentos.findTodosDetalhados();
  }

  /** Meses assinados pelo revisor disponíveis ao painel público (sem login). */
  @Transactional(readOnly = true)
  public List<Fechamento> listarMesesDisponiveisPainelPublico() {
    return fechamentos.findAssinados();
  }

  @Transactional
  public Fechamento fechar(YearMonth mes, String observacoes) {
    verificador.exigirAcao(Acao.FECHAR_MES);
    LocalDate competencia = mes.atDay(1);
    if (fechamentos.existsByMes(competencia)) {
      throw new CampoInvalidoException("mes", "Este mês já foi fechado.");
    }
    ChecklistFechamento checklist = checklistService.avaliar(mes);
    if (!checklist.prontoParaFechar()) {
      List<String> pendencias =
          checklist.itens().stream()
              .filter(i -> !i.isOk())
              .map(ItemChecklistFechamento::titulo)
              .toList();
      throw new CampoInvalidoException(
          "checklist",
          "Não é possível fechar o mês com pré-condições pendentes: "
              + String.join("; ", pendencias)
              + ".");
    }
    String saldosJson = SerializadorSaldosFechamento.serializar(checklist.saldos());
    Usuario autor = usuarioGerenciado();
    Fechamento salvo =
        fechamentos.save(
            Fechamento.fechar(
                competencia, autor, OffsetDateTime.now(clock), saldosJson, observacoes));
    return salvo;
  }

  @Transactional
  public Fechamento assinar(YearMonth mes, String observacaoRevisor) {
    verificador.exigirAcao(Acao.ASSINAR_FECHAMENTO);
    Fechamento fechamento =
        fechamentos
            .findDetalhadoPorMes(mes.atDay(1))
            .orElseThrow(() ->
                new CampoInvalidoException(
                    "mes", "Este mês ainda não foi fechado pelo responsável financeiro."));
    if (fechamento.isAssinado()) {
      throw new CampoInvalidoException("mes", "Este fechamento já foi assinado.");
    }
    fechamento.assinar(usuarioGerenciado(), OffsetDateTime.now(clock), observacaoRevisor);
    notificacao.notificarMesAssinado(fechamento);
    return fechamento;
  }

  private Usuario usuarioGerenciado() {
    Usuario atual = usuarioAtual.obter();
    if (atual.getId() != null) {
      return usuarios.findById(atual.getId()).orElseThrow();
    }
    return usuarios.findByEmail(atual.getEmail()).orElseThrow();
  }
}
