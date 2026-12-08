package br.com.condominio.financeiro.extrato;

/** Lançada quando um arquivo OFX não pode ser interpretado (FIN-049). */
public class OfxInvalidoException extends RuntimeException {

  public OfxInvalidoException(String mensagem) {
    super(mensagem);
  }

  public OfxInvalidoException(String mensagem, Throwable causa) {
    super(mensagem, causa);
  }
}
