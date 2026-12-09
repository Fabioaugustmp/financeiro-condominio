package br.com.condominio.financeiro.transparencia;

import br.com.condominio.financeiro.painel.GastoCategoria;
import br.com.condominio.financeiro.relatorio.LinhaPrevistoRealizado;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.List;

/** Dados públicos e anonimizados de um mês assinado para o painel dos moradores (FIN-067). */
public record PainelPublico(
    List<YearMonth> mesesAssinados,
    YearMonth mes,
    OffsetDateTime assinadoEm,
    BigDecimal totalEntradas,
    BigDecimal totalAdiantamentoGarantidora,
    BigDecimal totalSaidas,
    String comparacaoMesAnterior,
    List<SaldoPublico> saldosPorConta,
    BigDecimal saldoTotalContas,
    BigDecimal saldoFundoReserva,
    List<GastoCategoria> gastosPorCategoriaMes,
    List<GastoCategoria> gastosPorCategoriaAno,
    List<LinhaPrevistoRealizado> previstoRealizadoMes,
    BigDecimal totalPrevistoMes,
    BigDecimal totalRealizadoMes,
    List<EvolucaoMensalPublica> evolucao12Meses,
    List<ContratoPublico> contratos,
    List<DespesaPublica> despesasDoMes) {}
