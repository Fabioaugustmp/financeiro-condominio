package br.com.condominio.financeiro.transparencia;

import br.com.condominio.financeiro.armazenamento.ArmazenamentoArquivos;
import br.com.condominio.financeiro.armazenamento.AssinadorUrlArquivo;
import br.com.condominio.financeiro.cadastro.conta.Conta;
import br.com.condominio.financeiro.cadastro.conta.ContaRepository;
import br.com.condominio.financeiro.cadastro.conta.TipoConta;
import br.com.condominio.financeiro.cadastro.fornecedor.TipoFornecedor;
import br.com.condominio.financeiro.comum.AcessoNegadoException;
import br.com.condominio.financeiro.comum.Formatadores;
import br.com.condominio.financeiro.comum.RegistroNaoEncontradoException;
import br.com.condominio.financeiro.despesa.Comprovante;
import br.com.condominio.financeiro.despesa.ComprovanteRepository;
import br.com.condominio.financeiro.despesa.ConteudoComprovante;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaRepository;
import br.com.condominio.financeiro.despesa.StatusDespesa;
import br.com.condominio.financeiro.despesa.TotalPorCategoria;
import br.com.condominio.financeiro.entrada.Entrada;
import br.com.condominio.financeiro.entrada.EntradaRepository;
import br.com.condominio.financeiro.fechamento.Fechamento;
import br.com.condominio.financeiro.fechamento.FechamentoRepository;
import br.com.condominio.financeiro.fechamento.SaldoContaFechamento;
import br.com.condominio.financeiro.fechamento.SerializadorSaldosFechamento;
import br.com.condominio.financeiro.painel.GastoCategoria;
import br.com.condominio.financeiro.relatorio.FornecedoresContratosService;
import br.com.condominio.financeiro.relatorio.FundoReservaService;
import br.com.condominio.financeiro.relatorio.MesFundoReserva;
import br.com.condominio.financeiro.relatorio.PrevistoRealizadoService;
import br.com.condominio.financeiro.relatorio.RelatorioFundoReserva;
import br.com.condominio.financeiro.relatorio.RelatorioPrevistoRealizado;
import br.com.condominio.financeiro.relatorio.ResumoContratoRelatorio;
import br.com.condominio.financeiro.relatorio.ResumoMesPrevistoRealizado;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Monta o painel público de transparência para moradores (FIN-067, FIN-078): somente leitura, sem
 * login, apenas meses assinados pelo revisor, comprovantes por URL assinada de validade curta e sem
 * exposição de dados pessoais.
 */
@Service
public class TransparenciaService {

  public static final String ROTULO_REEMBOLSO_MORADOR = "Reembolso a morador";
  public static final Duration VALIDADE_URL_COMPROVANTE = Duration.ofMinutes(15);

  private static final BigDecimal CEM = new BigDecimal("100");
  private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");
  private static final Set<StatusDespesa> STATUS_PAGOS =
      Set.of(StatusDespesa.PAGA, StatusDespesa.CONCILIADA, StatusDespesa.MIGRADA);

  private final FechamentoRepository fechamentos;
  private final DespesaRepository despesas;
  private final ComprovanteRepository comprovantes;
  private final EntradaRepository entradas;
  private final ContaRepository contas;
  private final PrevistoRealizadoService previstoRealizadoService;
  private final FundoReservaService fundoReservaService;
  private final FornecedoresContratosService contratosService;
  private final ArmazenamentoArquivos armazenamento;
  private final AssinadorUrlArquivo assinador;
  private final Formatadores fmt;
  private final Clock clock;

  public TransparenciaService(
      FechamentoRepository fechamentos,
      DespesaRepository despesas,
      ComprovanteRepository comprovantes,
      EntradaRepository entradas,
      ContaRepository contas,
      PrevistoRealizadoService previstoRealizadoService,
      FundoReservaService fundoReservaService,
      FornecedoresContratosService contratosService,
      ArmazenamentoArquivos armazenamento,
      AssinadorUrlArquivo assinador,
      Formatadores fmt,
      Clock clock) {
    this.fechamentos = fechamentos;
    this.despesas = despesas;
    this.comprovantes = comprovantes;
    this.entradas = entradas;
    this.contas = contas;
    this.previstoRealizadoService = previstoRealizadoService;
    this.fundoReservaService = fundoReservaService;
    this.contratosService = contratosService;
    this.armazenamento = armazenamento;
    this.assinador = assinador;
    this.fmt = fmt;
    this.clock = clock;
  }

  /**
   * Monta os dados públicos de um mês assinado. Se {@code mesSolicitado} for informado e não
   * estiver assinado, lança {@link RegistroNaoEncontradoException} (404). Se for nulo e ainda não
   * houver nenhum mês assinado, devolve {@code null}.
   */
  @Transactional(readOnly = true)
  public PainelPublico montar(YearMonth mesSolicitado, String busca) {
    List<Fechamento> assinados = fechamentos.findAssinados();
    List<YearMonth> mesesAssinados =
        assinados.stream().map(f -> YearMonth.from(f.getMes())).toList();

    Fechamento escolhido;
    if (mesSolicitado != null) {
      LocalDate alvo = mesSolicitado.atDay(1);
      escolhido =
          assinados.stream()
              .filter(f -> f.getMes().equals(alvo))
              .findFirst()
              .orElseThrow(() ->
                  new RegistroNaoEncontradoException(
                      "Este mês não está disponível no painel de transparência."));
    } else {
      if (assinados.isEmpty()) {
        return null;
      }
      escolhido = assinados.get(0);
    }

    YearMonth mes = YearMonth.from(escolhido.getMes());
    LocalDate inicioMes = mes.atDay(1);
    LocalDate fimMes = mes.atEndOfMonth();

    BigDecimal totalEntradas = zero();
    BigDecimal totalAdiantamento = zero();
    for (Entrada e : entradas.findNoPeriodoParaRelatorio(inicioMes, fimMes)) {
      BigDecimal v = dinheiro(e.getValor());
      totalEntradas = totalEntradas.add(v);
      if (e.isDivida()) {
        totalAdiantamento = totalAdiantamento.add(v);
      }
    }

    YearMonth mesAnterior = mes.minusMonths(1);
    RelatorioPrevistoRealizado prMes = previstoRealizadoService.calcularSemPerfil(mes, mes);
    BigDecimal totalSaidas = prMes.totalRealizado();
    BigDecimal saidasAnterior =
        dinheiro(
            despesas.somarValorLiquidoPagoNoPeriodo(
                mesAnterior.atDay(1), mesAnterior.atEndOfMonth()));
    String comparacaoMesAnterior = descreverComparacao(totalSaidas, saidasAnterior, mesAnterior);

    Map<Long, TipoConta> tiposPorContaId = new HashMap<>();
    for (Conta c : contas.findAll()) {
      tiposPorContaId.put(c.getId(), c.getTipo());
    }
    List<SaldoPublico> saldosPublicos = new ArrayList<>();
    BigDecimal saldoTotalContas = zero();
    BigDecimal saldoFundoReserva = zero();
    for (SaldoContaFechamento s :
        SerializadorSaldosFechamento.desserializar(escolhido.getSaldos())) {
      BigDecimal saldo = dinheiro(s.saldoExtrato() != null ? s.saldoExtrato() : s.saldoCalculado());
      boolean fr = tiposPorContaId.get(s.contaId()) == TipoConta.APLICACAO_FUNDO_RESERVA;
      saldosPublicos.add(new SaldoPublico(s.contaNome(), saldo, fr));
      saldoTotalContas = saldoTotalContas.add(saldo);
      if (fr) {
        saldoFundoReserva = saldoFundoReserva.add(saldo);
      }
    }

    List<GastoCategoria> categoriasMes =
        montarBarrasCategoria(
            despesas.somarPagoPorCategoriaNoPeriodo(inicioMes, fimMes), totalSaidas);
    LocalDate inicioAno = LocalDate.of(mes.getYear(), 1, 1);
    List<TotalPorCategoria> totaisAno = despesas.somarPagoPorCategoriaNoPeriodo(inicioAno, fimMes);
    BigDecimal somaAno =
        totaisAno.stream().map(t -> dinheiro(t.getTotal())).reduce(zero(), BigDecimal::add);
    List<GastoCategoria> categoriasAno = montarBarrasCategoria(totaisAno, somaAno);

    YearMonth inicio12 = mes.minusMonths(11);
    RelatorioPrevistoRealizado pr12 = previstoRealizadoService.calcularSemPerfil(inicio12, mes);
    RelatorioFundoReserva fr12 = fundoReservaService.calcularSemPerfil(inicio12, mes);
    Map<YearMonth, BigDecimal> frPorMes = new HashMap<>();
    for (MesFundoReserva m : fr12.porMes()) {
      frPorMes.put(m.mes(), m.pagoFundoReserva());
    }
    List<EvolucaoMensalPublica> evolucao = new ArrayList<>();
    for (ResumoMesPrevistoRealizado m : pr12.totaisPorMes()) {
      evolucao.add(
          new EvolucaoMensalPublica(
              m.mes(), m.realizado(), frPorMes.getOrDefault(m.mes(), zero())));
    }

    List<ContratoPublico> contratosPublicos =
        contratosService.listarContratosVigentesSemPerfil().stream()
            .map(this::paraContratoPublico)
            .toList();

    List<Despesa> pagasMes = despesas.findPagasDetalhadasNoPeriodo(inicioMes, fimMes);
    List<Long> despesaIds = pagasMes.stream().map(Despesa::getId).toList();
    Map<Long, List<Comprovante>> compPorDespesa = new LinkedHashMap<>();
    if (!despesaIds.isEmpty()) {
      for (Comprovante c : comprovantes.findByDespesaIdInOrderByIdAsc(despesaIds)) {
        compPorDespesa.computeIfAbsent(c.getDespesa().getId(), k -> new ArrayList<>()).add(c);
      }
    }

    String termo = busca == null ? "" : busca.trim().toLowerCase(PT_BR);
    List<DespesaPublica> despesasPublicas = new ArrayList<>();
    for (Despesa d : pagasMes) {
      String fornecedorExibido =
          d.getFornecedor().getTipo() == TipoFornecedor.MORADOR
              ? ROTULO_REEMBOLSO_MORADOR
              : d.getFornecedor().getNome();
      String categoriaNome = d.getCategoria().getNome();
      if (!termo.isEmpty()
          && !fornecedorExibido.toLowerCase(PT_BR).contains(termo)
          && !categoriaNome.toLowerCase(PT_BR).contains(termo)) {
        continue;
      }

      List<ComprovantePublico> links = new ArrayList<>();
      for (Comprovante c : compPorDespesa.getOrDefault(d.getId(), List.of())) {
        if (c.getUrlExterna() != null && !c.getUrlExterna().isBlank()) {
          links.add(new ComprovantePublico("Ver", c.getUrlExterna(), true));
        } else if (c.getArquivoChave() != null && !c.getArquivoChave().isBlank()) {
          String urlAssinada =
              armazenamento.urlAssinada(c.getArquivoChave(), VALIDADE_URL_COMPROVANTE);
          boolean externa = urlAssinada.startsWith("http://") || urlAssinada.startsWith("https://");
          links.add(new ComprovantePublico("Ver", urlAssinada, externa));
        }
      }

      LocalDate dataExibida =
          d.getDataPagamento() != null ? d.getDataPagamento() : d.getCompetencia();
      despesasPublicas.add(
          new DespesaPublica(
              dataExibida, fornecedorExibido, categoriaNome, dinheiro(d.getValorLiquido()), links));
    }

    return new PainelPublico(
        mesesAssinados,
        mes,
        escolhido.getAssinadoEm(),
        totalEntradas,
        totalAdiantamento,
        totalSaidas,
        comparacaoMesAnterior,
        saldosPublicos,
        saldoTotalContas,
        saldoFundoReserva,
        categoriasMes,
        categoriasAno,
        prMes.linhasPorCategoria(),
        prMes.totalPrevisto(),
        prMes.totalRealizado(),
        evolucao,
        contratosPublicos,
        despesasPublicas);
  }

  /**
   * Entrega comprovante público somente mediante URL assinada válida e não expirada, e somente se
   * pertencer a uma despesa paga de mês assinado pelo revisor (FIN-078).
   */
  @Transactional(readOnly = true)
  public ConteudoComprovante abrirComprovanteAssinado(String chave, long exp, String sig) {
    AssinadorUrlArquivo.ResultadoValidacao validacao =
        assinador.validar(chave, exp, sig, clock.instant());
    if (validacao != AssinadorUrlArquivo.ResultadoValidacao.VALIDA) {
      throw new AcessoNegadoException();
    }

    List<Comprovante> candidatos = comprovantes.findDetalhadosComDespesaPorArquivoChave(chave);
    for (Comprovante comp : candidatos) {
      Despesa d = comp.getDespesa();
      if (d == null || d.isTransferenciaMigrada() || !STATUS_PAGOS.contains(d.getStatus())) {
        continue;
      }
      LocalDate dataRef = d.getDataPagamento() != null ? d.getDataPagamento() : d.getCompetencia();
      boolean mesAssinado =
          fechamentos
              .findByMes(dataRef.withDayOfMonth(1))
              .map(Fechamento::isAssinado)
              .orElse(false);
      if (mesAssinado) {
        return new ConteudoComprovante(comp, armazenamento.abrir(chave));
      }
    }
    throw new RegistroNaoEncontradoException("Comprovante não disponível.");
  }

  private ContratoPublico paraContratoPublico(ResumoContratoRelatorio r) {
    String reajuste;
    if (r.reajustePercentual() != null) {
      reajuste =
          "+"
              + fmt.percentual(r.reajustePercentual())
              + (r.reajusteCompetencia() != null
                  ? " em " + fmt.competencia(r.reajusteCompetencia())
                  : "");
    } else {
      reajuste = "Sem reajuste";
    }
    return new ContratoPublico(
        r.fornecedorNome(),
        r.objeto(),
        r.valorReferencia(),
        reajuste,
        r.parcelasRestantes(),
        r.parcelasTotais());
  }

  private List<GastoCategoria> montarBarrasCategoria(
      List<TotalPorCategoria> totais, BigDecimal totalGeral) {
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
      BigDecimal pct =
          totalGeral.signum() > 0
              ? valor.multiply(CEM).divide(totalGeral, 1, RoundingMode.HALF_EVEN)
              : BigDecimal.ZERO.setScale(1, RoundingMode.HALF_EVEN);
      BigDecimal largura =
          maior.signum() > 0 && valor.signum() > 0
              ? valor.multiply(CEM).divide(maior, 1, RoundingMode.HALF_EVEN).min(CEM)
              : BigDecimal.ZERO;
      itens.add(new GastoCategoria(t.getCategoriaId(), t.getCategoriaNome(), valor, pct, largura));
    }
    return itens;
  }

  private String descreverComparacao(BigDecimal atual, BigDecimal anterior, YearMonth mesAnterior) {
    String nomeAnterior = fmt.nomeMes(mesAnterior.getMonthValue()).toLowerCase(PT_BR);
    if (anterior.signum() == 0) {
      return "Sem pagamentos em " + nomeAnterior;
    }
    BigDecimal diff = atual.subtract(anterior);
    if (diff.signum() > 0) {
      return fmt.dinheiro(diff) + " acima de " + nomeAnterior;
    }
    if (diff.signum() < 0) {
      return fmt.dinheiro(diff.abs()) + " abaixo de " + nomeAnterior;
    }
    return "Igual a " + nomeAnterior;
  }

  private static BigDecimal zero() {
    return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
  }

  private static BigDecimal dinheiro(BigDecimal valor) {
    return valor == null ? zero() : valor.setScale(2, RoundingMode.HALF_EVEN);
  }
}
