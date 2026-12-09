package br.com.condominio.financeiro.alerta;

import br.com.condominio.financeiro.aprovacao.AprovacaoRepository;
import br.com.condominio.financeiro.comum.Formatadores;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaRepository;
import br.com.condominio.financeiro.fechamento.FechamentoRepository;
import br.com.condominio.financeiro.notificacao.EmailService;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Rotinas agendadas da FIN-061:
 *
 * <ul>
 *   <li>Diário às 8h (horário de São Paulo): gera alerta {@code A09} e envia e-mail para quem
 *       lançou cada despesa {@code APROVADA} há mais de 5 dias sem pagamento.
 *   <li>Todo dia 5 às 8h: envia lembrete ao {@code FINANCEIRO} caso o mês anterior ainda não tenha
 *       sido fechado.
 * </ul>
 */
@Service
public class RotinaAlertasELembretesService {

  public static final int DIAS_LIMITE_PAGAMENTO = 5;
  public static final int DIA_LEMBRETE_FECHAMENTO = 5;

  private final DespesaRepository despesas;
  private final AprovacaoRepository aprovacoes;
  private final AlertaService alertaService;
  private final FechamentoRepository fechamentos;
  private final UsuarioRepository usuarios;
  private final EmailService emailService;
  private final Formatadores fmt;
  private final Clock clock;

  public RotinaAlertasELembretesService(
      DespesaRepository despesas,
      AprovacaoRepository aprovacoes,
      AlertaService alertaService,
      FechamentoRepository fechamentos,
      UsuarioRepository usuarios,
      EmailService emailService,
      Formatadores fmt,
      Clock clock) {
    this.despesas = despesas;
    this.aprovacoes = aprovacoes;
    this.alertaService = alertaService;
    this.fechamentos = fechamentos;
    this.usuarios = usuarios;
    this.emailService = emailService;
    this.fmt = fmt;
    this.clock = clock;
  }

  @Scheduled(cron = "${notificacao.agendamento.a09-cron:0 0 8 * * *}", zone = "America/Sao_Paulo")
  @Transactional
  public int executarVerificacaoA09Agendada() {
    return verificarDespesasAprovadasSemPagamento(clock);
  }

  @Transactional
  public int verificarDespesasAprovadasSemPagamento(Clock relogio) {
    OffsetDateTime limite = OffsetDateTime.now(relogio).minusDays(DIAS_LIMITE_PAGAMENTO);
    List<Despesa> aprovadas = despesas.findAprovadasParaPagamento();
    int alertasCriados = 0;

    for (Despesa despesa : aprovadas) {
      OffsetDateTime aprovadaEm =
          aprovacoes.findUltimaDataAprovacao(despesa.getId()).orElse(despesa.getAtualizadoEm());
      if (aprovadaEm == null || !aprovadaEm.isBefore(limite)) {
        continue;
      }
      Optional<Alerta> novo =
          alertaService.registrarSeNovo(
              despesa,
              "A09",
              "Despesa aprovada há mais de " + DIAS_LIMITE_PAGAMENTO + " dias sem pagamento.");
      if (novo.isPresent()) {
        alertasCriados++;
        notificarA09(despesa);
      }
    }
    return alertasCriados;
  }

  @Scheduled(
      cron = "${notificacao.agendamento.lembrete-fechamento-cron:0 0 8 5 * *}",
      zone = "America/Sao_Paulo")
  @Transactional(readOnly = true)
  public boolean executarLembreteFechamentoAgendado() {
    return enviarLembreteFechamento(clock);
  }

  @Transactional(readOnly = true)
  public boolean enviarLembreteFechamento(Clock relogio) {
    LocalDate hoje = LocalDate.now(relogio);
    if (hoje.getDayOfMonth() != DIA_LEMBRETE_FECHAMENTO) {
      return false;
    }
    YearMonth mesAnterior = YearMonth.from(hoje).minusMonths(1);
    if (fechamentos.existsByMes(mesAnterior.atDay(1))) {
      return false;
    }
    List<String> financeiros =
        usuarios.findByPerfilInAndAtivoTrueOrderByNomeAsc(List.of(Perfil.FINANCEIRO)).stream()
            .map(Usuario::getEmail)
            .toList();
    if (financeiros.isEmpty()) {
      return false;
    }
    String mesTexto = fmt.competencia(mesAnterior.atDay(1));
    Map<String, Object> vars = new LinkedHashMap<>();
    vars.put("mes", mesTexto);
    emailService.agendarEnvio(
        financeiros,
        "Lembrete de fechamento: " + mesTexto + " ainda está aberto",
        "lembrete-fechamento",
        vars);
    return true;
  }

  private void notificarA09(Despesa despesa) {
    Usuario lancador = despesa.getLancadoPor();
    if (lancador == null || !lancador.isAtivo()) {
      return;
    }
    Map<String, Object> vars = new LinkedHashMap<>();
    vars.put("codigo", despesa.getCodigo());
    vars.put("fornecedor", despesa.getFornecedor().getNome());
    vars.put("competencia", fmt.competencia(despesa.getCompetencia()));
    vars.put("valorTotal", fmt.dinheiro(despesa.getValorTotal()));
    vars.put("descricao", despesa.getDescricao());
    emailService.agendarEnvio(
        List.of(lancador.getEmail()),
        "Despesa aprovada sem pagamento há mais de 5 dias: " + despesa.getCodigo(),
        "alerta-a09-sem-pagamento",
        vars);
  }
}
