package br.com.condominio.financeiro.usuario;

/** Nenhum usuário foi escolhido para agir. A tela redireciona para /escolher-usuario. */
public class UsuarioNaoEscolhidoException extends RuntimeException {

  public UsuarioNaoEscolhidoException() {
    super("Nenhum usuário escolhido para esta ação.");
  }
}
