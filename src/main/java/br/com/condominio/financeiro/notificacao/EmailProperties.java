package br.com.condominio.financeiro.notificacao;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Configurações de envio de e-mail do sistema (FIN-044). */
@ConfigurationProperties(prefix = "notificacao.email")
public class EmailProperties {

  private String remetente = "financeiro@condominio.local";
  private boolean habilitado = true;

  public String getRemetente() {
    return remetente;
  }

  public void setRemetente(String remetente) {
    this.remetente = remetente == null ? "financeiro@condominio.local" : remetente.trim();
  }

  public boolean isHabilitado() {
    return habilitado;
  }

  public void setHabilitado(boolean habilitado) {
    this.habilitado = habilitado;
  }
}
