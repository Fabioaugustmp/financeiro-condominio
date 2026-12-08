package br.com.condominio.financeiro.despesa;

import br.com.condominio.financeiro.comum.RevisaoEntidade;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Linha do histórico Envers de uma despesa, desacoplada de proxies JPA (FIN-032). */
public record HistoricoDespesa(
    long numero,
    OffsetDateTime momento,
    String autor,
    String acao,
    StatusDespesa status,
    BigDecimal valorTotal,
    String nfNumero,
    String descricao,
    String motivoCancelamento) {

  public static HistoricoDespesa de(RevisaoEntidade<Despesa> revisao) {
    Despesa estado = revisao.estado();
    return new HistoricoDespesa(
        revisao.numero(),
        revisao.momento(),
        revisao.autor(),
        revisao.acao(),
        estado.getStatus(),
        estado.getValorTotal(),
        estado.getNfNumero(),
        estado.getDescricao(),
        estado.getMotivoCancelamento());
  }
}
