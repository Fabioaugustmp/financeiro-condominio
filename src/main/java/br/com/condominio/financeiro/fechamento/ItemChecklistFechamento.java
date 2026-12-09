package br.com.condominio.financeiro.fechamento;

/** Uma linha do checklist de fechamento mensal com status, explicação e link para resolução. */
public record ItemChecklistFechamento(
    String codigo,
    String titulo,
    EstadoPreCondicao estado,
    String detalhe,
    String linkAcao,
    String rotuloAcao) {

  public boolean isOk() {
    return estado == EstadoPreCondicao.OK;
  }
}
