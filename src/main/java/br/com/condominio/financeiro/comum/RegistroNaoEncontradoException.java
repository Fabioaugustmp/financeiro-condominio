package br.com.condominio.financeiro.comum;

/** O registro pedido não existe. A tela mostra a página de não encontrado (404). */
public class RegistroNaoEncontradoException extends RuntimeException {

  public RegistroNaoEncontradoException(String mensagem) {
    super(mensagem);
  }
}
