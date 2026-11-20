package br.com.condominio.financeiro.armazenamento;

/** O arquivo não é aceito: tipo proibido, tamanho acima do limite ou conteúdo vazio. */
public class ArquivoInvalidoException extends RuntimeException {

  public ArquivoInvalidoException(String mensagem) {
    super(mensagem);
  }
}
