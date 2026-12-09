package br.com.condominio.financeiro.painel;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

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
    List<ParcelaVencendo> parcelasVencendo) {}
