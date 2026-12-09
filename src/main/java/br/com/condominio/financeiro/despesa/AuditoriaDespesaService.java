package br.com.condominio.financeiro.despesa;

import br.com.condominio.financeiro.alerta.Alerta;
import br.com.condominio.financeiro.alerta.AlertaRepository;
import br.com.condominio.financeiro.aprovacao.Aprovacao;
import br.com.condominio.financeiro.aprovacao.AprovacaoRepository;
import br.com.condominio.financeiro.comum.Formatadores;
import br.com.condominio.financeiro.comum.HistoricoEnvers;
import br.com.condominio.financeiro.comum.RevisaoEntidade;
import br.com.condominio.financeiro.extrato.LancamentoExtrato;
import br.com.condominio.financeiro.extrato.LancamentoExtratoRepository;
import br.com.condominio.financeiro.usuario.Acao;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Monta a linha do tempo unificada de auditoria de uma despesa (FIN-060), consolidando alterações
 * do Envers (campo, antes e depois), aprovações/recusas, alertas/respostas e conciliação bancária.
 */
@Service
public class AuditoriaDespesaService {

  private final HistoricoEnvers historicoEnvers;
  private final AprovacaoRepository aprovacoes;
  private final AlertaRepository alertas;
  private final LancamentoExtratoRepository lancamentos;
  private final VerificadorPerfil verificador;
  private final Formatadores fmt;

  public AuditoriaDespesaService(
      HistoricoEnvers historicoEnvers,
      AprovacaoRepository aprovacoes,
      AlertaRepository alertas,
      LancamentoExtratoRepository lancamentos,
      VerificadorPerfil verificador,
      Formatadores fmt) {
    this.historicoEnvers = historicoEnvers;
    this.aprovacoes = aprovacoes;
    this.alertas = alertas;
    this.lancamentos = lancamentos;
    this.verificador = verificador;
    this.fmt = fmt;
  }

  @Transactional(readOnly = true)
  public List<EventoHistoricoDespesa> linhaDoTempo(Long despesaId) {
    verificador.exigirAcao(Acao.VISUALIZAR);
    List<EventoHistoricoDespesa> eventos = new ArrayList<>();
    adicionarRevisoesEnvers(despesaId, eventos);
    adicionarAprovacoes(despesaId, eventos);
    adicionarAlertas(despesaId, eventos);
    adicionarConciliacao(despesaId, eventos);
    eventos.sort(
        Comparator.comparing(
            EventoHistoricoDespesa::momento, Comparator.nullsLast(Comparator.reverseOrder())));
    return List.copyOf(eventos);
  }

  private void adicionarRevisoesEnvers(Long despesaId, List<EventoHistoricoDespesa> destino) {
    List<RevisaoEntidade<Despesa>> revisoes =
        new ArrayList<>(historicoEnvers.listar(Despesa.class, despesaId));
    revisoes.sort(Comparator.comparingLong(RevisaoEntidade::numero));

    Despesa estadoAnterior = null;
    for (RevisaoEntidade<Despesa> rev : revisoes) {
      Despesa atual = rev.estado();
      if (estadoAnterior == null) {
        List<MudancaCampo> iniciais = new ArrayList<>();
        iniciais.add(new MudancaCampo("Status", "—", atual.getStatus().getRotulo()));
        iniciais.add(new MudancaCampo("Descrição", "—", texto(atual.getDescricao())));
        iniciais.add(new MudancaCampo("Valor líquido", "—", dinheiro(atual.getValorLiquido())));
        iniciais.add(new MudancaCampo("Valor total", "—", dinheiro(atual.getValorTotal())));
        destino.add(
            new EventoHistoricoDespesa(
                rev.momento(), "Criado", rev.autor(), "Despesa registrada", List.copyOf(iniciais)));
      } else {
        List<MudancaCampo> diffs = comparar(estadoAnterior, atual);
        if (!diffs.isEmpty()) {
          destino.add(
              new EventoHistoricoDespesa(
                  rev.momento(),
                  "Alterado",
                  rev.autor(),
                  diffs.size() + " campo(s) alterado(s)",
                  List.copyOf(diffs)));
        }
      }
      estadoAnterior = atual;
    }
  }

  private void adicionarAprovacoes(Long despesaId, List<EventoHistoricoDespesa> destino) {
    for (Aprovacao ap : aprovacoes.findDetalhadasPorDespesa(despesaId)) {
      String autor = ap.getUsuario().getNome() + " (" + ap.getPerfilNoMomento().getRotulo() + ")";
      List<MudancaCampo> mudancas = new ArrayList<>();
      mudancas.add(new MudancaCampo("Decisão", "Aguardando", ap.getDecisao().getRotulo()));
      if (ap.getMotivo() != null && !ap.getMotivo().isBlank()) {
        mudancas.add(new MudancaCampo("Motivo", "—", ap.getMotivo()));
      }
      destino.add(
          new EventoHistoricoDespesa(
              ap.getDataHora(),
              ap.getDecisao().getRotulo(),
              autor,
              "Aprovação registrada",
              List.copyOf(mudancas)));
    }
  }

  private void adicionarAlertas(Long despesaId, List<EventoHistoricoDespesa> destino) {
    for (Alerta a : alertas.findDetalhadosPorDespesa(despesaId)) {
      destino.add(
          new EventoHistoricoDespesa(
              a.getCriadoEm(),
              "Alerta " + a.getRegra(),
              "Sistema",
              a.getMensagem(),
              List.of(new MudancaCampo("Alerta " + a.getRegra(), "—", a.getMensagem()))));
      if (a.isRespondido()) {
        String autorResp = a.getRespondidoPor() == null ? "Gestão" : a.getRespondidoPor().getNome();
        destino.add(
            new EventoHistoricoDespesa(
                a.getRespondidoEm(),
                "Resposta de alerta",
                autorResp,
                "Resposta ao alerta " + a.getRegra(),
                List.of(
                    new MudancaCampo(
                        "Resposta (" + a.getRegra() + ")", "Sem resposta", a.getResposta()))));
      }
    }
  }

  private void adicionarConciliacao(Long despesaId, List<EventoHistoricoDespesa> destino) {
    lancamentos
        .findDetalhadoPorDespesaId(despesaId)
        .ifPresent(l -> destino.add(eventoConciliacao(l)));
  }

  private EventoHistoricoDespesa eventoConciliacao(LancamentoExtrato l) {
    OffsetDateTime momento = l.getAtualizadoEm() != null ? l.getAtualizadoEm() : l.getImportadoEm();
    String autor = l.getConciliadoPor() == null ? "Sistema" : l.getConciliadoPor().getNome();
    String metodo = l.getMetodo() == null ? "—" : l.getMetodo().getRotulo();
    List<MudancaCampo> mudancas = new ArrayList<>();
    mudancas.add(
        new MudancaCampo(
            "Extrato bancário",
            "Não conciliada",
            l.getConta().getNome() + " · " + data(l.getData()) + " · " + l.getMemo()));
    mudancas.add(new MudancaCampo("Método", "—", metodo));
    if (l.getMotivoManual() != null && !l.getMotivoManual().isBlank()) {
      mudancas.add(new MudancaCampo("Motivo manual", "—", l.getMotivoManual()));
    }
    return new EventoHistoricoDespesa(
        momento,
        "Conciliação",
        autor,
        "Conciliada no extrato (" + metodo + ")",
        List.copyOf(mudancas));
  }

  private List<MudancaCampo> comparar(Despesa antes, Despesa depois) {
    List<MudancaCampo> diffs = new ArrayList<>();
    registrarSeMudou(
        diffs, "Status", antes.getStatus().getRotulo(), depois.getStatus().getRotulo());
    registrarSeMudou(diffs, "Descrição", texto(antes.getDescricao()), texto(depois.getDescricao()));
    registrarSeMudou(
        diffs,
        "Competência",
        competencia(antes.getCompetencia()),
        competencia(depois.getCompetencia()));
    registrarSeMudou(diffs, "Nº da NF", texto(antes.getNfNumero()), texto(depois.getNfNumero()));
    registrarSeMudou(diffs, "Data da NF", data(antes.getNfData()), data(depois.getNfData()));
    registrarSeMudou(
        diffs, "Vencimento", data(antes.getVencimento()), data(depois.getVencimento()));
    registrarSeMudou(
        diffs,
        "Data de pagamento",
        data(antes.getDataPagamento()),
        data(depois.getDataPagamento()));
    registrarSeMudou(
        diffs,
        "Conta",
        antes.getConta() == null ? "—" : antes.getConta().getNome(),
        depois.getConta() == null ? "—" : depois.getConta().getNome());
    registrarSeMudou(
        diffs,
        "Forma de pagamento",
        antes.getFormaPagamento().getRotulo(),
        depois.getFormaPagamento().getRotulo());
    registrarSeMudou(
        diffs,
        "Origem do recurso",
        antes.getOrigemRecurso().getRotulo(),
        depois.getOrigemRecurso().getRotulo());
    registrarSeMudou(
        diffs,
        "Valor líquido",
        dinheiro(antes.getValorLiquido()),
        dinheiro(depois.getValorLiquido()));
    registrarSeMudou(
        diffs, "ISS retido", dinheiro(antes.getIssRetido()), dinheiro(depois.getIssRetido()));
    registrarSeMudou(
        diffs,
        "Imposto federal retido",
        dinheiro(antes.getFederalRetido()),
        dinheiro(depois.getFederalRetido()));
    registrarSeMudou(
        diffs, "Valor total", dinheiro(antes.getValorTotal()), dinheiro(depois.getValorTotal()));
    registrarSeMudou(
        diffs,
        "Justificativa",
        texto(antes.getJustificativaValor()),
        texto(depois.getJustificativaValor()));
    registrarSeMudou(
        diffs,
        "Motivo do cancelamento",
        texto(antes.getMotivoCancelamento()),
        texto(depois.getMotivoCancelamento()));
    return diffs;
  }

  private static void registrarSeMudou(
      List<MudancaCampo> diffs, String campo, String antes, String depois) {
    if (!Objects.equals(antes, depois)) {
      diffs.add(new MudancaCampo(campo, antes, depois));
    }
  }

  private String dinheiro(BigDecimal valor) {
    return valor == null ? "—" : fmt.dinheiro(valor);
  }

  private String data(LocalDate data) {
    return data == null ? "—" : fmt.data(data);
  }

  private String competencia(LocalDate comp) {
    return comp == null ? "—" : fmt.competencia(comp);
  }

  private static String texto(String s) {
    return s == null || s.isBlank() ? "—" : s;
  }
}
