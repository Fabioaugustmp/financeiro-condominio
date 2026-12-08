package br.com.condominio.financeiro.espelho;

import java.util.List;
import java.util.Optional;

/** Metadados básicos da planilha lidos via Google Sheets API v4 (FIN-081). */
public record MetadadosPlanilha(String titulo, String locale, List<AbaMetadados> abas) {

  public Optional<AbaMetadados> abaPorNome(String nome) {
    return abas.stream().filter(a -> a.titulo().equals(nome)).findFirst();
  }

  public record AbaMetadados(int sheetId, String titulo) {}
}
