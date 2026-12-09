package br.com.condominio.financeiro.fechamento;

import br.com.condominio.financeiro.alerta.AlertaRepository;
import br.com.condominio.financeiro.cadastro.conta.Conta;
import br.com.condominio.financeiro.cadastro.conta.ContaRepository;
import br.com.condominio.financeiro.comum.Formatadores;
import br.com.condominio.financeiro.despesa.DespesaRepository;
import br.com.condominio.financeiro.entrada.EntradaRepository;
import br.com.condominio.financeiro.entrada.TransferenciaInternaRepository;
import br.com.condominio.financeiro.extrato.ImportacaoExtrato;
import br.com.condominio.financeiro.extrato.ImportacaoExtratoRepository;
import br.com.condominio.financeiro.extrato.LancamentoExtrato;
import br.com.condominio.financeiro.extrato.LancamentoExtratoRepository;
import br.com.condominio.financeiro.extrato.StatusConciliacao;
import br.com.condominio.financeiro.usuario.Acao;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Avalia o checklist de pré-condições para fechamento de um mês (ESPECIFICACAO, seção 3; FIN-055).
 * Pré-condições adicionais (como a conferência do espelho no FIN-088) entram via {@link
 * VerificadorPreCondicaoFechamento}.
 */
@Service
public class ChecklistFechamentoService {

  public static final String COD_EXTRATO_COMPLETO = "EXTRATO_COMPLETO";
  public static final String COD_SEM_PENDENCIAS_EXTRATO = "SEM_PENDENCIAS_EXTRATO";
  public static final String COD_ALERTAS_RESPONDIDOS = "ALERTAS_RESPONDIDOS";
  public static final String COD_SALDO_CONFERE = "SALDO_CONFERE";

  private final ContaRepository contas;
  private final ImportacaoExtratoRepository importacoes;
  private final LancamentoExtratoRepository lancamentos;
  private final AlertaRepository alertas;
  private final DespesaRepository despesas;
  private final EntradaRepository entradas;
  private final TransferenciaInternaRepository transferencias;
  private final List<VerificadorPreCondicaoFechamento> verificadoresAdicionais;
  private final VerificadorPerfil verificador;
  private final Formatadores fmt;

  public ChecklistFechamentoService(
      ContaRepository contas,
      ImportacaoExtratoRepository importacoes,
      LancamentoExtratoRepository lancamentos,
      AlertaRepository alertas,
      DespesaRepository despesas,
      EntradaRepository entradas,
      TransferenciaInternaRepository transferencias,
      List<VerificadorPreCondicaoFechamento> verificadoresAdicionais,
      VerificadorPerfil verificador,
      Formatadores fmt) {
    this.contas = contas;
    this.importacoes = importacoes;
    this.lancamentos = lancamentos;
    this.alertas = alertas;
    this.despesas = despesas;
    this.entradas = entradas;
    this.transferencias = transferencias;
    this.verificadoresAdicionais = verificadoresAdicionais;
    this.verificador = verificador;
    this.fmt = fmt;
  }

  @Transactional(readOnly = true)
  public ChecklistFechamento avaliar(YearMonth mes) {
    verificador.exigirAcao(Acao.VISUALIZAR);
    LocalDate inicio = mes.atDay(1);
    LocalDate fim = mes.atEndOfMonth();
    List<Conta> todasContas = contas.findAllByOrderByNomeAsc();

    List<SaldoContaFechamento> saldos = new ArrayList<>();
    ItemChecklistFechamento itemExtrato = avaliarExtratoCompleto(todasContas, inicio, fim);
    ItemChecklistFechamento itemPendencias = avaliarPendenciasExtrato(inicio, fim);
    ItemChecklistFechamento itemAlertas = avaliarAlertasRespondidos(inicio);
    ItemChecklistFechamento itemSaldos = avaliarSaldos(todasContas, inicio, fim, saldos);

    List<ItemChecklistFechamento> itens = new ArrayList<>();
    itens.add(itemExtrato);
    itens.add(itemPendencias);
    itens.add(itemAlertas);
    itens.add(itemSaldos);
    for (VerificadorPreCondicaoFechamento adicional : verificadoresAdicionais) {
      itens.add(adicional.avaliar(mes));
    }
    return new ChecklistFechamento(mes, List.copyOf(itens), List.copyOf(saldos));
  }

  private ItemChecklistFechamento avaliarExtratoCompleto(
      List<Conta> todasContas, LocalDate inicio, LocalDate fim) {
    if (todasContas.isEmpty()) {
      return new ItemChecklistFechamento(
          COD_EXTRATO_COMPLETO,
          "Extrato importado do mês inteiro",
          EstadoPreCondicao.PENDENTE,
          "Nenhuma conta bancária cadastrada.",
          "/cadastros/contas",
          "Ver contas");
    }
    List<String> faltantes = new ArrayList<>();
    for (Conta conta : todasContas) {
      if (buscarImportacaoCobrindoMes(conta.getId(), inicio, fim).isEmpty()) {
        faltantes.add(conta.getNome());
      }
    }
    if (faltantes.isEmpty()) {
      return new ItemChecklistFechamento(
          COD_EXTRATO_COMPLETO,
          "Extrato importado do mês inteiro",
          EstadoPreCondicao.OK,
          "Todas as contas com extrato importado até " + fmt.data(fim) + ".",
          "/extrato",
          "Ver extratos");
    }
    return new ItemChecklistFechamento(
        COD_EXTRATO_COMPLETO,
        "Extrato importado do mês inteiro",
        EstadoPreCondicao.PENDENTE,
        "Falta extrato cobrindo todo o mês para: " + String.join(", ", faltantes) + ".",
        "/extrato",
        "Importar OFX");
  }

  private ItemChecklistFechamento avaliarPendenciasExtrato(LocalDate inicio, LocalDate fim) {
    List<LancamentoExtrato> doMes = lancamentos.findPorPeriodo(inicio, fim);
    long pendentes =
        doMes.stream().filter(l -> l.getStatusConciliacao() == StatusConciliacao.PENDENTE).count();
    long ambiguos =
        doMes.stream().filter(l -> l.getStatusConciliacao() == StatusConciliacao.AMBIGUO).count();
    long semCorrespondente =
        doMes.stream()
            .filter(l -> l.getStatusConciliacao() == StatusConciliacao.SEM_CORRESPONDENTE)
            .count();

    if (pendentes == 0 && ambiguos == 0 && semCorrespondente == 0) {
      return new ItemChecklistFechamento(
          COD_SEM_PENDENCIAS_EXTRATO,
          "Nenhum lançamento do extrato pendente",
          EstadoPreCondicao.OK,
          "Todos os lançamentos do extrato do mês foram conciliados ou tratados.",
          "/conciliacao",
          "Ver conciliação");
    }
    List<String> partes = new ArrayList<>();
    if (pendentes > 0) {
      partes.add(pendentes + " pendente(s)");
    }
    if (ambiguos > 0) {
      partes.add(ambiguos + " ambíguo(s)");
    }
    if (semCorrespondente > 0) {
      partes.add(semCorrespondente + " sem lançamento");
    }
    return new ItemChecklistFechamento(
        COD_SEM_PENDENCIAS_EXTRATO,
        "Nenhum lançamento do extrato pendente",
        EstadoPreCondicao.PENDENTE,
        String.join(", ", partes) + ".",
        "/conciliacao",
        "Conferir");
  }

  private ItemChecklistFechamento avaliarAlertasRespondidos(LocalDate competencia) {
    long abertos = alertas.countPendentesPorCompetencia(competencia);
    if (abertos == 0) {
      return new ItemChecklistFechamento(
          COD_ALERTAS_RESPONDIDOS,
          "Alertas respondidos",
          EstadoPreCondicao.OK,
          "Todos os alertas do mês foram respondidos.",
          "/alertas",
          "Ver alertas");
    }
    return new ItemChecklistFechamento(
        COD_ALERTAS_RESPONDIDOS,
        "Alertas respondidos",
        EstadoPreCondicao.PENDENTE,
        abertos + " alerta(s) sem resposta no mês.",
        "/alertas",
        "Ver alertas");
  }

  private ItemChecklistFechamento avaliarSaldos(
      List<Conta> todasContas,
      LocalDate inicio,
      LocalDate fim,
      List<SaldoContaFechamento> saldosSaida) {
    if (todasContas.isEmpty()) {
      return new ItemChecklistFechamento(
          COD_SALDO_CONFERE,
          "Saldo calculado igual ao extrato",
          EstadoPreCondicao.PENDENTE,
          "Nenhuma conta cadastrada para conferência de saldo.",
          "/cadastros/contas",
          "Ver contas");
    }
    List<String> okDetalhes = new ArrayList<>();
    List<String> divergencias = new ArrayList<>();
    for (Conta conta : todasContas) {
      BigDecimal calculado = calcularSaldoContaAte(conta, fim);
      Optional<ImportacaoExtrato> imp = buscarImportacaoCobrindoMes(conta.getId(), inicio, fim);
      BigDecimal saldoExtrato = imp.map(ImportacaoExtrato::getSaldoFinal).orElse(null);
      BigDecimal diferenca =
          saldoExtrato == null
              ? null
              : calculado.subtract(saldoExtrato).setScale(2, RoundingMode.HALF_EVEN);
      SaldoContaFechamento saldo =
          new SaldoContaFechamento(
              conta.getId(), conta.getNome(), calculado, saldoExtrato, diferenca);
      saldosSaida.add(saldo);

      if (saldo.confere()) {
        okDetalhes.add(conta.getNome() + ": " + fmt.dinheiro(calculado));
      } else if (saldoExtrato == null) {
        divergencias.add(conta.getNome() + ": extrato sem saldo final");
      } else {
        divergencias.add(
            conta.getNome()
                + ": calculado "
                + fmt.dinheiro(calculado)
                + " ≠ extrato "
                + fmt.dinheiro(saldoExtrato)
                + " (diferença "
                + fmt.dinheiro(diferenca)
                + ")");
      }
    }
    if (divergencias.isEmpty()) {
      return new ItemChecklistFechamento(
          COD_SALDO_CONFERE,
          "Saldo calculado igual ao extrato",
          EstadoPreCondicao.OK,
          String.join(" · ", okDetalhes),
          "/conciliacao",
          "Ver conciliação");
    }
    return new ItemChecklistFechamento(
        COD_SALDO_CONFERE,
        "Saldo calculado igual ao extrato",
        EstadoPreCondicao.ERRO,
        String.join(" · ", divergencias),
        "/conciliacao",
        "Conferir lançamentos");
  }

  /**
   * Calcula o saldo contábil da conta na data {@code fim}: saldo inicial + entradas +
   * transferências recebidas − despesas pagas/conciliadas/migradas (valor líquido) − transferências
   * enviadas (valor + tarifa).
   */
  public BigDecimal calcularSaldoContaAte(Conta conta, LocalDate fim) {
    LocalDate inicioSaldo = conta.getDataSaldoInicial();
    if (fim.isBefore(inicioSaldo)) {
      return conta.getSaldoInicial().setScale(2, RoundingMode.HALF_EVEN);
    }
    BigDecimal totalEntradas = entradas.somarValorAte(conta.getId(), inicioSaldo, fim);
    BigDecimal totalTransfIn = transferencias.somarEntradasAte(conta.getId(), inicioSaldo, fim);
    BigDecimal totalDespesas = despesas.somarValorLiquidoPagoAte(conta.getId(), inicioSaldo, fim);
    BigDecimal totalTransfOut =
        transferencias.somarSaidasComTarifaAte(conta.getId(), inicioSaldo, fim);
    return conta
        .getSaldoInicial()
        .add(totalEntradas)
        .add(totalTransfIn)
        .subtract(totalDespesas)
        .subtract(totalTransfOut)
        .setScale(2, RoundingMode.HALF_EVEN);
  }

  private Optional<ImportacaoExtrato> buscarImportacaoCobrindoMes(
      Long contaId, LocalDate inicio, LocalDate fim) {
    return importacoes.findPorContaRecentes(contaId).stream()
        .filter(imp -> imp.getSaldoFinal() != null)
        .filter(imp -> imp.getDataInicio() == null || !imp.getDataInicio().isAfter(inicio))
        .filter(imp ->
            (imp.getDataSaldoFinal() != null && !imp.getDataSaldoFinal().isBefore(fim))
                || (imp.getDataFim() != null && !imp.getDataFim().isBefore(fim)))
        .findFirst();
  }
}
