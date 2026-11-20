package br.com.condominio.financeiro.carga;

/** O CSV não segue o formato esperado. A mensagem diz a linha. */
public class CsvInvalidoException extends RuntimeException {

  public CsvInvalidoException(String mensagem) {
    super(mensagem);
  }
}
