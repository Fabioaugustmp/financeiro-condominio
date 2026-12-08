package br.com.condominio.financeiro.espelho;

/** Situação de um evento na fila outbox do espelho (FIN-083). */
public enum StatusEspelhoEvento {
  PENDENTE("Pendente"),
  ENVIADO("Enviado"),
  ERRO("Erro"),
  DIVERGENTE("Divergente"),
  BLOQUEADO("Bloqueado");

  private final String rotulo;

  StatusEspelhoEvento(String rotulo) {
    this.rotulo = rotulo;
  }

  public String getRotulo() {
    return rotulo;
  }
}
