package br.com.condominio.financeiro.espelho;

import br.com.condominio.financeiro.despesa.Despesa;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Grava eventos do espelho na tabela {@code espelho_evento} dentro da mesma transação da mudança de
 * negócio (padrão outbox, FIN-083). Se a transação de negócio falhar, o evento também é desfeito.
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
    OffsetDateTime agora = OffsetDateTime.now(clock);
    List<Object> linha = formatador.linhaDespesa(despesa, agora, linksDrive);
    return enfileirar(
        AbaPlanilha.DESPESAS, "DESPESA", despesa.getId(), despesa.getCodigo(), operacao, linha);
  }
}
