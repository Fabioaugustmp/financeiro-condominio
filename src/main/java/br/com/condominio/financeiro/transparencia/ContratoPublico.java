package br.com.condominio.financeiro.transparencia;

import java.math.BigDecimal;

/** Contrato vigente exibido no painel público dos moradores (FIN-067). */
public record ContratoPublico(
    String fornecedorNome,
    String objeto,
    BigDecimal valorMensal,
    String ultimoReajuste,
    Integer parcelasRestantes,
    Integer parcelasTotais) {

  /** "14 de 24" para contrato com prazo; "Contínuo" quando não há número de parcelas (FIN-098). */
  public String parcelasTexto() {
    if (parcelasRestantes == null) {
      return "Contínuo";
    }
    return parcelasTotais == null
        ? parcelasRestantes.toString()
        : parcelasRestantes + " de " + parcelasTotais;
  }
}
