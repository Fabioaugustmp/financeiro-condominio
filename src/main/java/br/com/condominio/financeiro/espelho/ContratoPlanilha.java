package br.com.condominio.financeiro.espelho;

import java.util.List;

/**
 * Contrato exato das abas, faixas de colunas e cabeçalhos da planilha FinRPP (ESPELHO_PLANILHA,
 * seção 4). Qualquer divergência bloqueia o espelho antes de escrever.
 */
public final class ContratoPlanilha {

  public static final String LOCALE_EXIGIDO = "pt_BR";

  public static final List<String> CABECALHOS_DESPESAS =
      List.of(
          "Carimbo de data/hora",
          "Recebedor",
          "Item/Serviço",
          "Valor Liquido",
          "Parcelas",
          "Data de Pagamento",
          "Forma de Pagamento",
          "Origem de Pagamento",
          "Nº da Nota Fiscal",
          "Data da Nota Fiscal",
          "Valor do Imposto Retido - Municipal",
          "Valor do Imposto Retido - Federal",
          "Valor Total",
          "Mês",
          "Tipo de Gasto",
          "Nota Fiscal/Comprovante de Pagamento/Boleto/Ordem de Serviço");

  public static final List<String> CABECALHOS_ENTRADAS =
      List.of(
          "Carimbo de data/hora",
          "Pagante",
          "Valor",
          "Data da Entrada",
          "Item/Serviço/Evento",
          "Forma de Recebimento",
          "Tipo de Entrada",
          "Comprovante",
          "Mês");

  public static final List<String> CABECALHOS_FUNDO_RESERVA =
      List.of(
          "Carimbo de data/hora",
          "Movimentação",
          "Aplicação/Resgate",
          "Data da Aplicação/Resgate",
          "Valor Liquido",
          "Taxas/Tarifas",
          "Valor Bruto",
          "Motivo",
          "Comprovante",
          "Mês");

  private ContratoPlanilha() {}

  public static List<String> cabecalhos(AbaPlanilha aba) {
    return switch (aba) {
      case DESPESAS -> CABECALHOS_DESPESAS;
      case ENTRADAS -> CABECALHOS_ENTRADAS;
      case FUNDO_RESERVA -> CABECALHOS_FUNDO_RESERVA;
    };
  }

  /** Garante que a linha tem exatamente o número de colunas permitido (nunca escreve fora). */
  public static void validarLarguraLinha(AbaPlanilha aba, List<?> linha) {
    if (linha == null || linha.size() != aba.quantidadeColunas()) {
      int tamanho = linha == null ? 0 : linha.size();
      throw new ErroEspelhoException(
          "Linha para a aba "
              + aba.nome()
              + " tem "
              + tamanho
              + " coluna(s), esperado exatamente "
              + aba.quantidadeColunas()
              + " (A-"
              + aba.colunaFinal()
              + ").");
    }
  }
}
