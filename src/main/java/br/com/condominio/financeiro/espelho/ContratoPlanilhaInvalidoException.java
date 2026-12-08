package br.com.condominio.financeiro.espelho;

import java.util.List;

/** Lançada quando a planilha Google não bate com o contrato de cabeçalhos ou localidade pt_BR. */
public class ContratoPlanilhaInvalidoException extends ErroEspelhoException {

  private final List<String> problemas;

  public ContratoPlanilhaInvalidoException(List<String> problemas) {
    super("Contrato da planilha divergente: " + String.join("; ", problemas));
    this.problemas = List.copyOf(problemas);
  }

  public List<String> problemas() {
    return problemas;
  }
}
