package br.com.condominio.financeiro.aprovacao;

/** Filtros da fila "A aprovar" (FIN-041). */
public enum FiltroFilaAprovacao {
  TODAS("todas", "Todas"),
  COM_ALERTA("alerta", "Com alerta"),
  ACIMA_DO_LIMITE("limite", "Acima do limite");

  private final String codigo;
  private final String rotulo;

  FiltroFilaAprovacao(String codigo, String rotulo) {
    this.codigo = codigo;
    this.rotulo = rotulo;
  }

  public String getCodigo() {
    return codigo;
  }

  public String getRotulo() {
    return rotulo;
  }

  public static FiltroFilaAprovacao de(String codigo) {
    if (codigo == null || codigo.isBlank()) {
      return TODAS;
    }
    for (FiltroFilaAprovacao f : values()) {
      if (f.codigo.equalsIgnoreCase(codigo.trim())) {
        return f;
      }
    }
    return TODAS;
  }
}
