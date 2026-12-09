package br.com.condominio.financeiro.armazenamento;

import java.time.Duration;

/**
 * Guarda os comprovantes em armazenamento privado. A implementação local grava em uma pasta do
 * servidor; na produção, um armazenamento compatível com S3 (FIN-069).
 */
public interface ArmazenamentoArquivos {

  /** Valida e guarda o arquivo. Lança {@link ArquivoInvalidoException} se não for aceito. */
  ArquivoArmazenado salvar(ArquivoEnviado arquivo);

  /** Conteúdo de um arquivo guardado, pela chave devolvida em {@link #salvar}. */
  byte[] abrir(String chave);

  /** Gera uma URL assinada com validade curta para entrega controlada de comprovantes (FIN-078). */
  String urlAssinada(String chave, Duration validade);
}
