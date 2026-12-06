package br.com.condominio.financeiro.carga;

import java.util.List;

/** Resultado completo de uma execução da carga inicial, com totais por importador e gerais. */
public record ResultadoCarga(List<Item> itens) {

  public record Item(String nome, int criados, int ignorados, List<String> erros) {

    public boolean temErros() {
      return !erros.isEmpty();
    }
  }

  public int totalCriados() {
    return itens.stream().mapToInt(Item::criados).sum();
  }

  public int totalIgnorados() {
    return itens.stream().mapToInt(Item::ignorados).sum();
  }

  public int totalErros() {
    return itens.stream().mapToInt(item -> item.erros().size()).sum();
  }

  public boolean temErros() {
    return totalErros() > 0;
  }
}
