package br.com.condominio.financeiro.painel;

import br.com.condominio.financeiro.alerta.AlertaRepository;
import br.com.condominio.financeiro.aprovacao.AprovacaoService;
import br.com.condominio.financeiro.aprovacao.FiltroFilaAprovacao;
import br.com.condominio.financeiro.cadastro.alcada.AlcadaRepository;
import br.com.condominio.financeiro.cadastro.contrato.Contrato;
import br.com.condominio.financeiro.cadastro.contrato.ContratoRepository;
import br.com.condominio.financeiro.cadastro.orcamento.OrcamentoRepository;
import br.com.condominio.financeiro.comum.Formatadores;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaRepository;
import br.com.condominio.financeiro.despesa.OrigemRecurso;
import br.com.condominio.financeiro.despesa.StatusDespesa;
import br.com.condominio.financeiro.despesa.TotalPorCategoria;
import br.com.condominio.financeiro.espelho.EspelhoPainelService;
import br.com.condominio.financeiro.extrato.LancamentoExtratoRepository;
import br.com.condominio.financeiro.extrato.StatusConciliacao;
import br.com.condominio.financeiro.fechamento.FechamentoRepository;
import br.com.condominio.financeiro.usuario.Acao;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.UsuarioAtual;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consolida os indicadores, pendências por perfil, gastos por categoria e parcelas vencendo em 30
 * dias da tela Início (FIN-062).
 */
@Service
public class InicioService {

  private static final BigDecimal CEM = new BigDecimal("100");
  private static final List<StatusDespesa> STATUS_PAGOS =
      List.of(StatusDespesa.PAGA, StatusDespesa.CONCILIADA, StatusDespesa.MIGRADA);
  private static final List<StatusDespesa> STATUS_ABERTOS =
      List.of(StatusDespesa.LANCADA, StatusDespesa.APROVADA);

  private final DespesaRepository despesas;
  private final OrcamentoRepository orcamentos;
  private final ContratoRepository contratos;
  private final AlertaRepository alertas;
  private final LancamentoExtratoRepository extrato;
  private final FechamentoRepository fechamentos;
  private final AlcadaRepository alcadas;
  private final AprovacaoService aprovacaoService;
  private final EspelhoPainelService espelhoService;
  private final UsuarioAtual usuarioAtual;
  private final VerificadorPerfil verificador;
  private final Formatadores fmt;
  private final Clock clock;

  public InicioService(
      DespesaRepository despesas,
      OrcamentoRepository orcamentos,
      ContratoRepository contratos,
      AlertaRepository alertas,
      LancamentoExtratoRepository extrato,
      FechamentoRepository fechamentos,
      AlcadaRepository alcadas,
      AprovacaoService aprovacaoService,
      EspelhoPainelService espelhoService,
      UsuarioAtual usuarioAtual,
      VerificadorPerfil verificador,
      Formatadores fmt,
      Clock clock) {
    this.despesas = despesas;
    this.orcamentos = orcamentos;
    this.contratos = contratos;
    this.alertas = alertas;
    this.extrato = extrato;
    this.fechamentos = fechamentos;
    this.alcadas = alcadas;
    this.aprovacaoService = aprovacaoService;
    this.espelhoService = espelhoService;
    this.usuarioAtual = usuarioAtual;
    this.verificador = verificador;
    this.fmt = fmt;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public PainelInicio montar(YearMonth mes) {
    verificador.exigirAcao(Acao.VISUALIZAR);
    LocalDate inicioMes = mes.atDay(1);
    LocalDate fimMes = mes.atEndOfMonth();

    YearMonth mesAnterior = mes.minusMonths(1);
    BigDecimal pagoNoMes = dinheiro(despesas.somarValorLiquidoPagoNoPeriodo(inicioMes, fimMes));
    BigDecimal pagoMesAnterior =
        dinheiro(
            despesas.somarValorLiquidoPagoNoPeriodo(
                mesAnterior.atDay(1), mesAnterior.atEndOfMonth()));

    String comparacaoMesAnterior =
        descreverComparacaoMesAnterior(pagoNoMes, pagoMesAnterior, mesAnterior);

    BigDecimal previstoBruto =
        orcamentos.somarPrevistoPorAnoEMes(mes.getYear(), mes.getMonthValue());
    BigDecimal previstoNoMes = previstoBruto == null ? null : dinheiro(previstoBruto);
    String comparacaoPrevisto = descreverComparacaoPrevisto(pagoNoMes, previstoNoMes);

    BigDecimal pagoFundoReservaMes =
        dinheiro(
            despesas.somarValorLiquidoPagoPorOrigemNoPeriodo(
                OrigemRecurso.FUNDO_RESERVA, inicioMes, fimMes));
    BigDecimal percentualFundoReserva = calcularPercentual(pagoFundoReservaMes, pagoNoMes);
    BigDecimal pagoFundoReserva12Meses =
        dinheiro(
            despesas.somarValorLiquidoPagoPorOrigemNoPeriodo(
                OrigemRecurso.FUNDO_RESERVA, mes.minusMonths(11).atDay(1), fimMes));

    Perfil perfil = usuarioAtual.perfil();
    long alertasPendentes = alertas.countPendentes();
    List<PendenciaInicio> pendencias = montarPendenciasPorPerfil(perfil, alertasPendentes);
    long alertasExtra = perfil == Perfil.FINANCEIRO ? alertasPendentes : 0L;
    long errosEspelho =
        verificador.pode(Acao.EDITAR_CADASTROS) ? espelhoService.contarEventosComErro() : 0L;

    List<GastoCategoria> gastosPorCategoria =
        montarGastosPorCategoria(
            despesas.somarPagoPorCategoriaNoPeriodo(inicioMes, fimMes), pagoNoMes);

    List<ParcelaVencendo> parcelasVencendo = montarParcelasVencendo(LocalDate.now(clock));

    return new PainelInicio(
        mes,
        pagoNoMes,
        pagoMesAnterior,
        comparacaoMesAnterior,
        previstoNoMes,
        comparacaoPrevisto,
        pagoFundoReservaMes,
        percentualFundoReserva,
        pagoFundoReserva12Meses,
        pendencias,
        alertasExtra,
        errosEspelho,
        gastosPorCategoria,
        parcelasVencendo);
  }

  private List<PendenciaInicio> montarPendenciasPorPerfil(Perfil perfil, long alertasPendentes) {
    return switch (perfil) {
      case FINANCEIRO -> {
        long paraAprovar = contarFilaAprovacao();
        long saidasSemLancamento = extrato.countSaidasSemCorrespondente();
        long ambiguos = extrato.countByStatusConciliacao(StatusConciliacao.AMBIGUO);
        String detalheConciliacao = ambiguos > 0 ? ambiguos + " ambíguo(s) para conferir" : null;
        yield List.of(
            new PendenciaInicio(
                "Aguardando sua aprovação",
                paraAprovar,
                paraAprovar == 0 ? "Fila em dia" : null,
                "/a-aprovar",
                "Ver fila",
                false),
            new PendenciaInicio(
                "Saídas do banco sem lançamento",
                saidasSemLancamento,
                detalheConciliacao,
                "/conciliacao",
                "Conferir",
                saidasSemLancamento > 0));
      }
      case SINDICO -> {
        long paraAprovar = contarFilaAprovacao();
        yield List.of(
            new PendenciaInicio(
                "Aguardando sua aprovação",
                paraAprovar,
                paraAprovar == 0 ? "Fila em dia" : null,
                "/a-aprovar",
                "Ver fila",
                false),
            new PendenciaInicio(
                "Alertas sem resposta",
                alertasPendentes,
                alertasPendentes == 0 ? "Nenhum alerta pendente" : null,
                "/alertas",
                "Ver alertas",
                alertasPendentes > 0));
      }
      case LANCADOR -> {
        long aPagar = despesas.countByStatus(StatusDespesa.APROVADA);
        yield List.of(
            new PendenciaInicio(
                "Aprovadas para pagar",
                aPagar,
                aPagar == 0 ? "Nenhum pagamento pendente" : null,
                "/a-pagar",
                "Ver fila",
                false),
            new PendenciaInicio(
                "Alertas sem resposta",
                alertasPendentes,
                alertasPendentes == 0 ? "Nenhum alerta pendente" : null,
                "/alertas",
                "Ver alertas",
                alertasPendentes > 0));
      }
      case REVISOR -> {
        long paraAssinar = fechamentos.countByAssinadoEmIsNull();
        yield List.of(
            new PendenciaInicio(
                "Fechamentos para assinar",
                paraAssinar,
                paraAssinar == 0 ? "Nenhum fechamento pendente" : null,
                "/fechamento",
                "Ver fechamento",
                false),
            new PendenciaInicio(
                "Alertas sem resposta",
                alertasPendentes,
                alertasPendentes == 0 ? "Nenhum alerta pendente" : null,
                "/alertas",
                "Ver alertas",
                alertasPendentes > 0));
      }
      case ADMIN -> {
        long erros = espelhoService.contarEventosComErro();
        yield List.of(
            new PendenciaInicio(
                "Espelho com erro ou divergência",
                erros,
                erros == 0 ? "Espelho em dia" : null,
                "/espelho",
                "Ver espelho",
                erros > 0),
            new PendenciaInicio(
                "Alertas sem resposta",
                alertasPendentes,
                alertasPendentes == 0 ? "Nenhum alerta pendente" : null,
                "/alertas",
                "Ver alertas",
                alertasPendentes > 0));
      }
    };
  }

  private long contarFilaAprovacao() {
    if (alcadas.findFirstByOrderByVigenteDesdeDesc().isEmpty()) {
      return 0L;
    }
    return aprovacaoService.listarFila(FiltroFilaAprovacao.TODAS).size();
  }

  private List<GastoCategoria> montarGastosPorCategoria(
      List<TotalPorCategoria> totais, BigDecimal pagoNoMes) {
    if (totais.isEmpty()) {
      return List.of();
    }
    BigDecimal maior =
        totais.stream()
            .map(t -> dinheiro(t.getTotal()))
            .filter(v -> v.signum() > 0)
            .max(BigDecimal::compareTo)
            .orElse(BigDecimal.ZERO);

    List<GastoCategoria> itens = new ArrayList<>(totais.size());
    for (TotalPorCategoria t : totais) {
      BigDecimal valor = dinheiro(t.getTotal());
      BigDecimal percentual = calcularPercentual(valor, pagoNoMes);
      BigDecimal largura =
          maior.signum() > 0 && valor.signum() > 0
              ? valor.multiply(CEM).divide(maior, 1, RoundingMode.HALF_EVEN).min(CEM)
              : BigDecimal.ZERO;
      itens.add(
          new GastoCategoria(t.getCategoriaId(), t.getCategoriaNome(), valor, percentual, largura));
    }
    return itens;
  }

  private List<ParcelaVencendo> montarParcelasVencendo(LocalDate hoje) {
    LocalDate limite = hoje.plusDays(30);
    List<Despesa> abertasVencendo = despesas.findAbertasVencendoEntre(hoje, limite);

    List<ParcelaVencendo> resultado = new ArrayList<>();
    for (Despesa d : abertasVencendo) {
      String contratoOuDescricao =
          d.getContrato() != null ? d.getContrato().getObjeto() : d.getDescricao();
      resultado.add(
          new ParcelaVencendo(
              d.getFornecedor().getNome(),
              contratoOuDescricao,
              d.getParcela() + " de " + d.getTotalParcelas(),
              d.getVencimento(),
              dinheiro(d.getValorLiquido()),
              "/despesas/" + d.getId(),
              false));
    }

    List<Contrato> contratosParcelados = contratos.findVigentesComParcelas();
    if (!contratosParcelados.isEmpty()) {
      List<Long> contratoIds = contratosParcelados.stream().map(Contrato::getId).toList();
      Map<Long, Despesa> ultimaPagaPorContrato = new HashMap<>();
      for (Despesa d : despesas.findPorContratosComStatus(contratoIds, STATUS_PAGOS)) {
        ultimaPagaPorContrato.putIfAbsent(d.getContrato().getId(), d);
      }

      Set<String> abertasChaves = new HashSet<>();
      for (Despesa d : despesas.findPorContratosComStatus(contratoIds, STATUS_ABERTOS)) {
        abertasChaves.add(d.getContrato().getId() + "#" + d.getParcela());
      }

      for (Contrato c : contratosParcelados) {
        Despesa ultimaPaga = ultimaPagaPorContrato.get(c.getId());
        int pagas = ultimaPaga != null ? ultimaPaga.getParcela() : 0;
        if (pagas >= c.getParcelasTotais()) {
          continue;
        }
        int proxima = pagas + 1;
        if (abertasChaves.contains(c.getId() + "#" + proxima)) {
          continue;
        }
        LocalDate vencimentoProjetado = projetarVencimento(c, ultimaPaga);
        if (vencimentoProjetado == null
            || vencimentoProjetado.isBefore(hoje)
            || vencimentoProjetado.isAfter(limite)) {
          continue;
        }
        BigDecimal valorEstimado =
            ultimaPaga != null
                ? dinheiro(ultimaPaga.getValorLiquido())
                : (c.getValorMensalReferencia() == null
                    ? null
                    : dinheiro(c.getValorMensalReferencia()));
        resultado.add(
            new ParcelaVencendo(
                c.getFornecedor().getNome(),
                c.getObjeto(),
                proxima + " de " + c.getParcelasTotais(),
                vencimentoProjetado,
                valorEstimado,
                "/cadastros/contratos/" + c.getId(),
                true));
      }
    }

    resultado.sort(
        Comparator.comparing(ParcelaVencendo::vencimento)
            .thenComparing(ParcelaVencendo::fornecedorNome)
            .thenComparing(ParcelaVencendo::contratoOuDescricao));
    return resultado;
  }

  private static LocalDate projetarVencimento(Contrato contrato, Despesa ultimaPaga) {
    if (ultimaPaga != null) {
      LocalDate base =
          ultimaPaga.getVencimento() != null
              ? ultimaPaga.getVencimento()
              : ultimaPaga.getDataPagamento();
      return base == null ? null : base.plusMonths(1);
    }
    return contrato.getInicio();
  }

  private String descreverComparacaoMesAnterior(
      BigDecimal pagoNoMes, BigDecimal pagoMesAnterior, YearMonth mesAnterior) {
    String nomeAnterior =
        fmt.nomeMes(mesAnterior.getMonthValue())
            .toLowerCase(java.util.Locale.forLanguageTag("pt-BR"));
    if (pagoMesAnterior.signum() == 0) {
      return "Sem pagamentos em " + nomeAnterior;
    }
    BigDecimal diff = pagoNoMes.subtract(pagoMesAnterior);
    int cmp = diff.signum();
    if (cmp > 0) {
      return fmt.dinheiro(diff) + " acima de " + nomeAnterior;
    }
    if (cmp < 0) {
      return fmt.dinheiro(diff.abs()) + " abaixo de " + nomeAnterior;
    }
    return "Igual a " + nomeAnterior;
  }

  private String descreverComparacaoPrevisto(BigDecimal pagoNoMes, BigDecimal previstoNoMes) {
    if (previstoNoMes == null) {
      return null;
    }
    BigDecimal diff = pagoNoMes.subtract(previstoNoMes);
    if (diff.signum() > 0) {
      return "Previsto " + fmt.dinheiro(previstoNoMes) + " (" + fmt.dinheiro(diff) + " acima)";
    }
    if (diff.signum() < 0) {
      return "Previsto "
          + fmt.dinheiro(previstoNoMes)
          + " ("
          + fmt.dinheiro(diff.abs())
          + " abaixo)";
    }
    return "Previsto " + fmt.dinheiro(previstoNoMes) + " (exato)";
  }

  private static BigDecimal calcularPercentual(BigDecimal parte, BigDecimal total) {
    if (total.signum() <= 0) {
      return BigDecimal.ZERO.setScale(1, RoundingMode.HALF_EVEN);
    }
    return parte.multiply(CEM).divide(total, 1, RoundingMode.HALF_EVEN);
  }

  private static BigDecimal dinheiro(BigDecimal valor) {
    return valor == null
        ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN)
        : valor.setScale(2, RoundingMode.HALF_EVEN);
  }
}
