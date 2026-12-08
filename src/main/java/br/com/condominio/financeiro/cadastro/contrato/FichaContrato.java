package br.com.condominio.financeiro.cadastro.contrato;

import br.com.condominio.financeiro.despesa.Despesa;
import java.util.List;

/**
 * Ficha completa de um contrato (FIN-016): dados cadastrais, despesas ligadas, parcelas pagas x
 * totais, próxima parcela e último reajuste observado (calculados por consulta).
 */
public record FichaContrato(
    Contrato contrato,
    List<Despesa> despesas,
    Integer parcelasPagas,
    Integer proximaParcela,
    String ultimoReajuste) {

  public String resumoParcelas() {
    if (contrato.getParcelasTotais() == null) {
      return "Recorrente";
    }
    int pagas = parcelasPagas == null ? 0 : parcelasPagas;
    return pagas + " de " + contrato.getParcelasTotais();
  }

  public String resumoProximaParcela() {
    if (contrato.getParcelasTotais() == null) {
      return "—";
    }
    if (proximaParcela == null) {
      return "Concluído";
    }
    return proximaParcela + " de " + contrato.getParcelasTotais();
  }
}
