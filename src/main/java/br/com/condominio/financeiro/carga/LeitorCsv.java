package br.com.condominio.financeiro.carga;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Lê CSV em UTF-8 com cabeçalho. Aceita campos entre aspas (com vírgula dentro e aspas escapadas
 * com aspas dobradas) e BOM no início. Linha com número de campos diferente do cabeçalho é erro.
 */
public final class LeitorCsv {

  private LeitorCsv() {}

  /** Uma linha de dados, com os campos pelo nome do cabeçalho. */
  public record Linha(int numero, Map<String, String> campos) {

    public String get(String coluna) {
      return campos.getOrDefault(coluna, "");
    }
  }

  public static List<Linha> ler(Path arquivo) {
    try {
      return ler(Files.readString(arquivo, StandardCharsets.UTF_8));
    } catch (IOException e) {
      throw new UncheckedIOException("Não foi possível ler " + arquivo, e);
    }
  }

  public static List<Linha> ler(String conteudo) {
    String texto = conteudo.startsWith("﻿") ? conteudo.substring(1) : conteudo;
    List<List<String>> registros = registros(texto);
    if (registros.isEmpty()) {
      throw new CsvInvalidoException("O arquivo está vazio: falta o cabeçalho.");
    }
    List<String> cabecalho = registros.get(0);
    List<Linha> linhas = new ArrayList<>();
    for (int i = 1; i < registros.size(); i++) {
      List<String> valores = registros.get(i);
      if (valores.size() == 1 && valores.get(0).isBlank()) {
        continue;
      }
      if (valores.size() != cabecalho.size()) {
        throw new CsvInvalidoException(
            "Linha "
                + (i + 1)
                + " tem "
                + valores.size()
                + " campos; o cabeçalho tem "
                + cabecalho.size()
                + ".");
      }
      Map<String, String> campos = new LinkedHashMap<>();
      for (int c = 0; c < cabecalho.size(); c++) {
        campos.put(cabecalho.get(c).trim(), valores.get(c).trim());
      }
      linhas.add(new Linha(i + 1, campos));
    }
    return linhas;
  }

  /** Separa o texto em registros e campos, respeitando aspas. */
  private static List<List<String>> registros(String texto) {
    List<List<String>> registros = new ArrayList<>();
    List<String> registro = new ArrayList<>();
    StringBuilder campo = new StringBuilder();
    boolean entreAspas = false;
    for (int i = 0; i < texto.length(); i++) {
      char c = texto.charAt(i);
      if (entreAspas) {
        if (c == '"') {
          if (i + 1 < texto.length() && texto.charAt(i + 1) == '"') {
            campo.append('"');
            i++;
          } else {
            entreAspas = false;
          }
        } else {
          campo.append(c);
        }
      } else if (c == '"') {
        entreAspas = true;
      } else if (c == ',') {
        registro.add(campo.toString());
        campo.setLength(0);
      } else if (c == '\n' || c == '\r') {
        if (c == '\r' && i + 1 < texto.length() && texto.charAt(i + 1) == '\n') {
          i++;
        }
        registro.add(campo.toString());
        campo.setLength(0);
        registros.add(registro);
        registro = new ArrayList<>();
      } else {
        campo.append(c);
      }
    }
    if (entreAspas) {
      throw new CsvInvalidoException("Aspas sem fechamento no arquivo.");
    }
    if (campo.length() > 0 || !registro.isEmpty()) {
      registro.add(campo.toString());
      registros.add(registro);
    }
    return registros;
  }
}
