package br.com.condominio.financeiro.usuario;

/** O usuário escolhido não existe ou está inativo. */
public class UsuarioIndisponivelException extends RuntimeException {

  public UsuarioIndisponivelException() {
    super("Usuário inexistente ou inativo.");
  }
}
