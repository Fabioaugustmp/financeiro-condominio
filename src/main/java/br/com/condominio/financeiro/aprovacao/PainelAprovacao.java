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
}
