package br.com.condominio.financeiro.painel;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.List;
import java.util.Objects;

/** Dados consolidados da tela Início para um mês de referência (FIN-062). */
public record PainelInicio(
    YearMonth mes,
    BigDecimal pagoNoMes,
    BigDecimal pagoMesAnterior,
    String comparacaoMesAnterior,
    BigDecimal previstoNoMes,
    String comparacaoPrevisto,
    BigDecimal pagoFundoReservaMes,
    BigDecimal percentualFundoReservaMes,
    BigDecimal pagoFundoReserva12Meses,
    List<PendenciaInicio> pendencias,
    long alertasPendentesExtra,
    long errosEspelho,
    List<GastoCategoria> gastosPorCategoria,
    List<ParcelaVencendo> parcelasVencendo) {

  /** Categorias mostradas uma a uma; as demais aparecem somadas numa linha "Outras" (FIN-092). */
  static final int CATEGORIAS_NO_PAINEL = 6;

  private static final BigDecimal CEM = new BigDecimal("100");

  /** As maiores categorias do mês, na ordem de valor. */
  public List<GastoCategoria> gastosPrincipais() {
    return gastosPorCategoria.stream().limit(CATEGORIAS_NO_PAINEL).toList();
  }

  /** Soma das categorias fora das principais, ou {@code null} quando todas cabem no painel. */
  public GastoOutrasCategorias outrasCategorias() {
    List<GastoCategoria> resto = gastosPorCategoria.stream().skip(CATEGORIAS_NO_PAINEL).toList();
    if (resto.isEmpty()) {
      return null;
    }
    BigDecimal valor = somar(resto.stream().map(GastoCategoria::valor).toList());
    BigDecimal percentual =
        pagoNoMes.signum() > 0
            ? valor.multiply(CEM).divide(pagoNoMes, 1, RoundingMode.HALF_EVEN)
            : BigDecimal.ZERO.setScale(1);
    return new GastoOutrasCategorias(resto.size(), valor, percentual);
  }

  /** Total somado de todas as categorias do mês. */
  public BigDecimal totalPorCategoria() {
    return somar(gastosPorCategoria.stream().map(GastoCategoria::valor).toList());
  }

  /** Total das parcelas vencendo em 30 dias que já têm valor. */
  public BigDecimal totalParcelasVencendo() {
    return somar(parcelasVencendo.stream().map(ParcelaVencendo::valor).toList());
  }

  /** Pendências que pedem ação agora; viram faixa de alerta no topo da tela. */
  public List<PendenciaInicio> pendenciasUrgentes() {
    return pendencias.stream().filter(p -> p.alerta() && p.quantidade() > 0).toList();
  }

  private static BigDecimal somar(List<BigDecimal> valores) {
    return valores.stream()
        .filter(Objects::nonNull)
        .reduce(BigDecimal.ZERO, BigDecimal::add)
        .setScale(2, RoundingMode.HALF_EVEN);
  }
}
