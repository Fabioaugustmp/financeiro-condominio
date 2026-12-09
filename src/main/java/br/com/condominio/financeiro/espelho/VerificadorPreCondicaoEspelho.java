package br.com.condominio.financeiro.espelho;

import br.com.condominio.financeiro.despesa.DespesaRepository;
import br.com.condominio.financeiro.entrada.EntradaRepository;
import br.com.condominio.financeiro.entrada.TransferenciaInternaRepository;
import br.com.condominio.financeiro.fechamento.EstadoPreCondicao;
import br.com.condominio.financeiro.fechamento.ItemChecklistFechamento;
import br.com.condominio.financeiro.fechamento.VerificadorPreCondicaoFechamento;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Quinta pré-condição do fechamento mensal (FIN-088): a planilha espelho FinRPP do mês não pode ter
 * eventos com erro, divergentes, bloqueados ou (quando o espelho não está desligado) pendentes.
 */
@Component
public class VerificadorPreCondicaoEspelho implements VerificadorPreCondicaoFechamento {

  public static final String COD_ESPELHO_ATUALIZADO = "ESPELHO_ATUALIZADO";

  private static final List<StatusEspelhoEvento> STATUS_NAO_ENVIADOS =
      List.of(
          StatusEspelhoEvento.PENDENTE,
          StatusEspelhoEvento.ERRO,
          StatusEspelhoEvento.DIVERGENTE,
          StatusEspelhoEvento.BLOQUEADO);

  private final EspelhoProperties props;
  private final EspelhoEventoRepository eventos;
  private final DespesaRepository despesas;
  private final EntradaRepository entradas;
  private final TransferenciaInternaRepository transferencias;

  public VerificadorPreCondicaoEspelho(
      EspelhoProperties props,
      EspelhoEventoRepository eventos,
      DespesaRepository despesas,
      EntradaRepository entradas,
      TransferenciaInternaRepository transferencias) {
    this.props = props;
    this.eventos = eventos;
    this.despesas = despesas;
    this.entradas = entradas;
    this.transferencias = transferencias;
  }

  @Override
  public ItemChecklistFechamento avaliar(YearMonth mes) {
    LocalDate competencia = mes.atDay(1);
    List<EspelhoEvento> naoEnviados =
        eventos.findByStatusInOrderByCriadoEmDescIdDesc(STATUS_NAO_ENVIADOS).stream()
            .filter(e -> pertenceAoMes(e, competencia))
            .toList();

    long errosOuDivergentes =
        naoEnviados.stream().filter(e -> e.getStatus() != StatusEspelhoEvento.PENDENTE).count();
    long pendentes =
        naoEnviados.stream().filter(e -> e.getStatus() == StatusEspelhoEvento.PENDENTE).count();

    if (errosOuDivergentes > 0) {
      return new ItemChecklistFechamento(
          COD_ESPELHO_ATUALIZADO,
          "Planilha FinRPP atualizada",
          EstadoPreCondicao.ERRO,
          errosOuDivergentes + " evento(s) com erro, divergência ou bloqueio no espelho do mês.",
          "/espelho",
          "Ver espelho");
    }
    if (props.getModo() != ModoEspelho.DESLIGADO && pendentes > 0) {
      return new ItemChecklistFechamento(
          COD_ESPELHO_ATUALIZADO,
          "Planilha FinRPP atualizada",
          EstadoPreCondicao.PENDENTE,
          pendentes + " evento(s) ainda aguardando envio para a planilha.",
          "/espelho",
          "Ver espelho");
    }
    return new ItemChecklistFechamento(
        COD_ESPELHO_ATUALIZADO,
        "Planilha FinRPP atualizada",
        EstadoPreCondicao.OK,
        props.getModo() == ModoEspelho.DESLIGADO
            ? "Espelho desligado; sem divergências registradas."
            : "Todos os registros do mês sincronizados na planilha.",
        "/espelho",
        "Ver espelho");
  }

  private boolean pertenceAoMes(EspelhoEvento evento, LocalDate competencia) {
    return switch (evento.getTipoRegistro()) {
      case "DESPESA" ->
          despesas
              .findById(evento.getRegistroId())
              .map(d -> competencia.equals(d.getCompetencia()))
              .orElse(false);
      case "ENTRADA" ->
          entradas
              .findById(evento.getRegistroId())
              .map(e -> competencia.equals(e.getCompetencia()))
              .orElse(false);
      case "TRANSFERENCIA" ->
          transferencias
              .findById(evento.getRegistroId())
              .map(t -> competencia.equals(t.getCompetencia()))
              .orElse(false);
      default -> false;
    };
  }
}
