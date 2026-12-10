package br.com.condominio.financeiro.aprovacao;

import br.com.condominio.financeiro.despesa.StatusDespesa;
import java.util.List;

/** Dados do bloco de aprovação e linha do tempo na ficha da despesa (FIN-042). */
public record PainelAprovacao(
    Long despesaId,
    StatusDespesa status,
    List<Aprovacao> historico,
    int aprovacoesObtidas,
    int aprovacoesExigidas,
    boolean podeAprovar,
    String mensagem,
    String erro) {

  public PainelAprovacao comMensagem(String novaMensagem) {
    return new PainelAprovacao(
        despesaId,
        status,
        historico,
        aprovacoesObtidas,
        aprovacoesExigidas,
        podeAprovar,
        novaMensagem,
        null);
  }

  public PainelAprovacao comErro(String novoErro) {
    return new PainelAprovacao(
        despesaId,
        status,
        historico,
        aprovacoesObtidas,
        aprovacoesExigidas,
        podeAprovar,
        null,
        novoErro);
  }

  public String contador() {
    return aprovacoesObtidas + " de " + aprovacoesExigidas;
  }

  /** Aprovações ainda esperadas enquanto a despesa aguarda (FIN-094). Zero nos demais status. */
  public int aprovacoesFaltando() {
    if (status != StatusDespesa.LANCADA) {
      return 0;
    }
    return Math.max(0, aprovacoesExigidas - aprovacoesObtidas);
  }

  /** Texto da situação no cabeçalho da ficha: "Aguardando 1 de 2" ou o rótulo do status. */
  public String situacao() {
    if (status == StatusDespesa.LANCADA && aprovacoesExigidas > 0) {
      return "Aguardando " + contador();
    }
    return status.getRotulo();
  }

  /** Tom do badge de situação, nos valores do fragmento {@code fragmentos/status :: badge}. */
  public String tomSituacao() {
    return switch (status) {
      case LANCADA -> "pendencia";
      case APROVADA, PAGA, CONCILIADA -> "ok";
      case RECUSADA, CANCELADA -> "alerta";
      default -> "neutro";
    };
  }
}
