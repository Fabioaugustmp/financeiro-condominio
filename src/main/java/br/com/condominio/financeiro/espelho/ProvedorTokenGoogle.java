package br.com.condominio.financeiro.espelho;

/** Fornece um access token OAuth válido para chamadas às APIs do Google (FIN-081). */
@FunctionalInterface
public interface ProvedorTokenGoogle {

  String obterAccessToken();
}
