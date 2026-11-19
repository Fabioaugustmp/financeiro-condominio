package br.com.condominio.financeiro.comum;

/** O perfil do usuário atual não pode fazer esta ação. A tela mostra uma mensagem amigável. */
public class AcessoNegadoException extends RuntimeException {

  public AcessoNegadoException() {
    super("Seu perfil não pode fazer esta ação.");
  }
}
