package br.com.condominio.financeiro.carga;

import java.util.List;

/** Resultado de um importador: quantos criados, quantos já existiam e os erros por linha. */
public record ResumoImportacao(int criados, int ignorados, List<String> erros) {

  public static ResumoImportacao vazio() {
    return new ResumoImportacao(0, 0, List.of());
  }
}
