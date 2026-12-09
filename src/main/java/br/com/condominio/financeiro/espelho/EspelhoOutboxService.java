package br.com.condominio.financeiro.espelho;

import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.StatusDespesa;
import br.com.condominio.financeiro.entrada.Entrada;
import br.com.condominio.financeiro.entrada.OrigemEntrada;
import br.com.condominio.financeiro.entrada.TransferenciaInterna;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Grava eventos do espelho na tabela {@code espelho_evento} dentro da mesma transação da mudança de
 * negócio (padrão outbox, FIN-083/FIN-084). Se a transação de negócio falhar, o evento também é
 * desfeito. Despesas {@code MIGRADA} nunca geram evento.
 */
@Service
public class EspelhoOutboxService {

  private final EspelhoEventoRepository eventos;
  private final FormatadorEspelho formatador;
  private final Clock clock;

  public EspelhoOutboxService(
      EspelhoEventoRepository eventos, FormatadorEspelho formatador, Clock clock) {
    this.eventos = eventos;
    this.formatador = formatador;
    this.clock = clock;
  }

  @Transactional
  public EspelhoEvento enfileirar(
      AbaPlanilha aba,
      String tipoRegistro,
      Long registroId,
      String finId,
      OperacaoEspelho operacao,
      List<Object> linha) {
    ContratoPlanilha.validarLarguraLinha(aba, linha);
    String json = SerializadorLinhaEspelho.serializar(linha);
    EspelhoEvento evento =
        EspelhoEvento.pendente(
            aba, tipoRegistro, registroId, finId, operacao, json, OffsetDateTime.now(clock));
    return eventos.save(evento);
  }

  @Transactional
  public EspelhoEvento enfileirarDespesa(
      Despesa despesa, OperacaoEspelho operacao, List<String> linksDrive) {
    if (despesa.getStatus() == StatusDespesa.MIGRADA) {
      throw new ErroEspelhoException("Despesas migradas nunca devem gerar evento de espelho.");
    }
    OffsetDateTime agora = OffsetDateTime.now(clock);
    List<Object> linha = new ArrayList<>(formatador.linhaDespesa(despesa, agora, linksDrive));
    if (operacao == OperacaoEspelho.ATUALIZAR) {
      preservarCarimboOriginal(despesa.getCodigo(), linha);
    }
    return enfileirar(
        AbaPlanilha.DESPESAS, "DESPESA", despesa.getId(), despesa.getCodigo(), operacao, linha);
  }

  /**
   * Enfileira evento de espelho somente quando a despesa está {@code PAGA} (nunca para {@code
   * MIGRADA}, {@code LANCADA}, {@code APROVADA}, {@code RECUSADA} ou {@code CANCELADA}; FIN-084).
   */
  @Transactional
  public Optional<EspelhoEvento> enfileirarDespesaSeAplicavel(
      Despesa despesa, OperacaoEspelho operacao, List<String> linksDrive) {
    if (despesa.getStatus() != StatusDespesa.PAGA) {
      return Optional.empty();
    }
    if (despesa.isEstorno()) {
      Despesa original = despesa.getEstornoDe();
      if (original.getStatus() != StatusDespesa.MIGRADA
          && eventos.findByFinIdOrderByIdAsc(original.getCodigo()).isEmpty()) {
        return Optional.empty();
      }
    }
    return Optional.of(enfileirarDespesa(despesa, operacao, linksDrive));
  }

  /**
   * Enfileira evento na aba {@code Entradas} (A–I; FIN-085, FIN-087). Entradas com origem {@code
   * TRANSFERENCIA_INTERNA} ou estornos de entradas nunca espelhadas não geram evento.
   */
  @Transactional
  public Optional<EspelhoEvento> enfileirarEntradaSeAplicavel(
      Entrada entrada, OperacaoEspelho operacao, List<String> linksDrive) {
    if (entrada.getOrigem() == OrigemEntrada.TRANSFERENCIA_INTERNA) {
      return Optional.empty();
    }
    if (entrada.isEstorno()
        && eventos.findByFinIdOrderByIdAsc(entrada.getEstornoDe().getCodigo()).isEmpty()) {
      return Optional.empty();
    }
    OffsetDateTime agora = OffsetDateTime.now(clock);
    List<Object> linha = new ArrayList<>(formatador.linhaEntrada(entrada, agora, linksDrive));
    if (operacao == OperacaoEspelho.ATUALIZAR) {
      preservarCarimboOriginal(entrada.getCodigo(), linha);
    }
    return Optional.of(
        enfileirar(
            AbaPlanilha.ENTRADAS,
            "ENTRADA",
            entrada.getId(),
            entrada.getCodigo(),
            operacao,
            linha));
  }

  /**
   * Enfileira evento na aba {@code Fundo de Reserva/Poupança} (A–J; FIN-086) somente para
   * transferências entre conta corrente e fundo de reserva criadas no sistema (nunca migradas nem
   * transferências Sicoob ↔ Mercado Pago).
   */
  @Transactional
  public Optional<EspelhoEvento> enfileirarTransferenciaFundoSeAplicavel(
      TransferenciaInterna transferencia, OperacaoEspelho operacao, List<String> linksDrive) {
    if (!transferencia.envolveFundoReserva() || transferencia.getOrigemMigracaoCodigo() != null) {
      return Optional.empty();
    }
    OffsetDateTime agora = OffsetDateTime.now(clock);
    List<Object> linha =
        new ArrayList<>(formatador.linhaFundoReserva(transferencia, agora, linksDrive));
    if (operacao == OperacaoEspelho.ATUALIZAR) {
      preservarCarimboOriginal(transferencia.getCodigo(), linha);
    }
    return Optional.of(
        enfileirar(
            AbaPlanilha.FUNDO_RESERVA,
            "TRANSFERENCIA",
            transferencia.getId(),
            transferencia.getCodigo(),
            operacao,
            linha));
  }

  private void preservarCarimboOriginal(String finId, List<Object> linha) {
    List<EspelhoEvento> anteriores = eventos.findByFinIdOrderByIdAsc(finId);
    if (anteriores.isEmpty()) {
      return;
    }
    List<Object> primeiraLinha =
        SerializadorLinhaEspelho.desserializar(anteriores.get(0).getConteudoJson());
    if (!primeiraLinha.isEmpty() && !linha.isEmpty()) {
      linha.set(0, primeiraLinha.get(0));
    }
  }
}
