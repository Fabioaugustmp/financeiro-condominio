package br.com.condominio.financeiro.despesa;

import br.com.condominio.financeiro.armazenamento.ArquivoEnviado;

/** Comprovante enviado junto com a despesa: arquivo para upload ou link externo. */
public record AnexoComprovante(TipoComprovante tipo, ArquivoEnviado arquivo, String urlExterna) {

  public static AnexoComprovante deArquivo(TipoComprovante tipo, ArquivoEnviado arquivo) {
    return new AnexoComprovante(tipo, arquivo, null);
  }

  public static AnexoComprovante deUrlExterna(TipoComprovante tipo, String urlExterna) {
    return new AnexoComprovante(tipo, null, urlExterna);
  }
}
