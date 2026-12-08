package br.com.condominio.financeiro.espelho;

/** As três abas de dados da planilha FinRPP que o sistema espelha (ESPELHO_PLANILHA, seção 4). */
public enum AbaPlanilha {
  DESPESAS("Despesas", "P", 16),
  ENTRADAS("Entradas", "I", 9),
  FUNDO_RESERVA("Fundo de Reserva/Poupança", "J", 10);

  private final String nome;
  private final String colunaFinal;
  private final int quantidadeColunas;

  AbaPlanilha(String nome, String colunaFinal, int quantidadeColunas) {
    this.nome = nome;
    this.colunaFinal = colunaFinal;
    this.quantidadeColunas = quantidadeColunas;
  }

  public String nome() {
    return nome;
  }

  public String colunaFinal() {
    return colunaFinal;
  }

  public int quantidadeColunas() {
    return quantidadeColunas;
  }

  public String intervaloCabecalho() {
    return nome + "!A1:" + colunaFinal + "1";
  }

  public String intervaloColunaA() {
    return nome + "!A:A";
  }

  public String intervaloLinha(int linha1Based) {
    if (linha1Based < 2) {
      throw new IllegalArgumentException(
          "Linha de dados deve ser >= 2 (linha 1 é o cabeçalho), recebido: " + linha1Based);
    }
    return nome + "!A" + linha1Based + ":" + colunaFinal + linha1Based;
  }
}
