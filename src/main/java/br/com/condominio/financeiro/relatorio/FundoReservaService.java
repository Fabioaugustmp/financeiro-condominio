package br.com.condominio.financeiro.relatorio;

import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaRepository;
import br.com.condominio.financeiro.despesa.OrigemRecurso;
import br.com.condominio.financeiro.entrada.TransferenciaInterna;
import br.com.condominio.financeiro.entrada.TransferenciaInternaRepository;
import br.com.condominio.financeiro.usuario.Acao;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Relatório de uso do fundo de reserva por mês, aplicações, resgates e tarifas de resgate
 * (FIN-064).
 */
@Service
public class FundoReservaService {

  private static final int MAX_MESES = 24;

  private final DespesaRepository despesas;
  private final TransferenciaInternaRepository transferencias;
  private final VerificadorPerfil verificador;

  public FundoReservaService(
      DespesaRepository despesas,
      TransferenciaInternaRepository transferencias,
      VerificadorPerfil verificador) {
    this.despesas = despesas;
    this.transferencias = transferencias;
    this.verificador = verificador;
  }

  @Transactional(readOnly = true)
  public RelatorioFundoReserva gerar(YearMonth inicio, YearMonth fim) {
    verificador.exigirAcao(Acao.VER_RELATORIOS);
    return calcular(inicio, fim);
  }

  /** Reutilizado pelo painel público (FIN-067) para a evolução mensal do fundo de reserva. */
  @Transactional(readOnly = true)
  public RelatorioFundoReserva calcularSemPerfil(YearMonth inicio, YearMonth fim) {
    return calcular(inicio, fim);
  }

  private RelatorioFundoReserva calcular(YearMonth inicio, YearMonth fim) {
    if (inicio == null || fim == null) {
      throw new CampoInvalidoException("periodo", "Informe o mês inicial e o mês final.");
    }
    if (fim.isBefore(inicio)) {
      throw new CampoInvalidoException("fim", "O mês final não pode ser anterior ao mês inicial.");
    }
    List<YearMonth> meses = listarMeses(inicio, fim);
    if (meses.size() > MAX_MESES) {
      throw new CampoInvalidoException(
          "periodo", "Escolha um período de no máximo " + MAX_MESES + " meses.");
    }

    LocalDate dataInicio = inicio.atDay(1);
    LocalDate dataFim = fim.atEndOfMonth();

    Map<YearMonth, BigDecimal> pagoMes = inicializarMapa(meses);
    Map<YearMonth, BigDecimal> aplicacaoMes = inicializarMapa(meses);
    Map<YearMonth, BigDecimal> resgateMes = inicializarMapa(meses);
    Map<YearMonth, BigDecimal> tarifaMes = inicializarMapa(meses);

    BigDecimal totalPago = zero();
    List<DespesaFundoReserva> listaDespesas = new ArrayList<>();
    for (Despesa d :
        despesas.findPagasPorOrigemNoPeriodo(OrigemRecurso.FUNDO_RESERVA, dataInicio, dataFim)) {
      LocalDate dataRef = d.getDataPagamento() != null ? d.getDataPagamento() : d.getCompetencia();
      YearMonth ym = YearMonth.from(dataRef);
      BigDecimal valor = dinheiro(d.getValorLiquido());
      if (pagoMes.containsKey(ym)) {
        pagoMes.merge(ym, valor, BigDecimal::add);
      }
      totalPago = totalPago.add(valor);
      listaDespesas.add(
          new DespesaFundoReserva(
              d.getId(),
              d.getCodigo(),
              dataRef,
              d.getFornecedor().getNome(),
              d.getCategoria().getNome(),
              d.getDescricao(),
              valor));
    }

    BigDecimal totalAplicacoes = zero();
    BigDecimal totalResgates = zero();
    BigDecimal totalTarifas = zero();
    List<MovimentoFundoReserva> movimentacoes = new ArrayList<>();

    for (TransferenciaInterna t : transferencias.findNoPeriodoDetalhadas(dataInicio, dataFim)) {
      if (!t.envolveFundoReserva()) {
        continue;
      }
      YearMonth ym = YearMonth.from(t.getData());
      BigDecimal valor = dinheiro(t.getValor());
      BigDecimal tarifa = dinheiro(t.getTarifa());
      if (t.isAplicacaoFundo()) {
        if (aplicacaoMes.containsKey(ym)) {
          aplicacaoMes.merge(ym, valor, BigDecimal::add);
        }
        totalAplicacoes = totalAplicacoes.add(valor);
        movimentacoes.add(
            new MovimentoFundoReserva(
                t.getData(),
                t.getCodigo(),
                "Aplicação",
                valor,
                tarifa,
                valor.add(tarifa),
                t.getMotivo()));
      } else if (t.isResgateFundo()) {
        if (resgateMes.containsKey(ym)) {
          resgateMes.merge(ym, valor, BigDecimal::add);
          tarifaMes.merge(ym, tarifa, BigDecimal::add);
        }
        totalResgates = totalResgates.add(valor);
        totalTarifas = totalTarifas.add(tarifa);
        movimentacoes.add(
            new MovimentoFundoReserva(
                t.getData(),
                t.getCodigo(),
                "Resgate",
                valor,
                tarifa,
                valor.add(tarifa),
                t.getMotivo()));
      }
    }

    List<MesFundoReserva> porMes = new ArrayList<>(meses.size());
    for (YearMonth ym : meses) {
      porMes.add(
          new MesFundoReserva(
              ym, pagoMes.get(ym), aplicacaoMes.get(ym), resgateMes.get(ym), tarifaMes.get(ym)));
    }

    return new RelatorioFundoReserva(
        inicio,
        fim,
        totalPago,
        totalAplicacoes,
        totalResgates,
        totalTarifas,
        totalResgates.add(totalTarifas),
        porMes,
        movimentacoes,
        listaDespesas);
  }

  private static List<YearMonth> listarMeses(YearMonth inicio, YearMonth fim) {
    List<YearMonth> meses = new ArrayList<>();
    YearMonth atual = inicio;
    while (!atual.isAfter(fim)) {
      meses.add(atual);
      atual = atual.plusMonths(1);
    }
    return meses;
  }

  private static Map<YearMonth, BigDecimal> inicializarMapa(List<YearMonth> meses) {
    Map<YearMonth, BigDecimal> mapa = new LinkedHashMap<>();
    for (YearMonth ym : meses) {
      mapa.put(ym, zero());
    }
    return mapa;
  }

  private static BigDecimal zero() {
    return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
  }

  private static BigDecimal dinheiro(BigDecimal valor) {
    return valor == null ? zero() : valor.setScale(2, RoundingMode.HALF_EVEN);
  }
}
