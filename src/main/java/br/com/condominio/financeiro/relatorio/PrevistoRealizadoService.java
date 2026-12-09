package br.com.condominio.financeiro.relatorio;

import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.orcamento.Orcamento;
import br.com.condominio.financeiro.cadastro.orcamento.OrcamentoRepository;
import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaRepository;
import br.com.condominio.financeiro.usuario.Acao;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Relatório Previsto x realizado por categoria e mês (FIN-063). Exclui transferências internas e
 * despesas não pagas.
 */
@Service
public class PrevistoRealizadoService {

  private static final BigDecimal CEM = new BigDecimal("100");
  private static final int MAX_MESES = 24;

  private final DespesaRepository despesas;
  private final OrcamentoRepository orcamentos;
  private final VerificadorPerfil verificador;

  public PrevistoRealizadoService(
      DespesaRepository despesas, OrcamentoRepository orcamentos, VerificadorPerfil verificador) {
    this.despesas = despesas;
    this.orcamentos = orcamentos;
    this.verificador = verificador;
  }

  /** Gera o relatório para usuários da gestão com permissão de relatórios (FIN-063). */
  @Transactional(readOnly = true)
  public RelatorioPrevistoRealizado gerar(YearMonth inicio, YearMonth fim) {
    verificador.exigirAcao(Acao.VER_RELATORIOS);
    return calcular(inicio, fim);
  }

  /**
   * Cálculo sem checagem de perfil, reutilizado pelo painel público (FIN-067) após validação de mês
   * assinado.
   */
  @Transactional(readOnly = true)
  public RelatorioPrevistoRealizado calcularSemPerfil(YearMonth inicio, YearMonth fim) {
    return calcular(inicio, fim);
  }

  private RelatorioPrevistoRealizado calcular(YearMonth inicio, YearMonth fim) {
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

    Map<Long, String> nomesCategorias = new LinkedHashMap<>();
    Map<Long, Map<YearMonth, BigDecimal>> previstoPorCatMes = new HashMap<>();
    Map<Long, Map<YearMonth, BigDecimal>> realizadoPorCatMes = new HashMap<>();

    int inicioYm = inicio.getYear() * 100 + inicio.getMonthValue();
    int fimYm = fim.getYear() * 100 + fim.getMonthValue();
    for (Orcamento o : orcamentos.findNoPeriodo(inicioYm, fimYm)) {
      Categoria c = o.getCategoria();
      nomesCategorias.putIfAbsent(c.getId(), c.getNome());
      YearMonth ym = YearMonth.of(o.getAno(), o.getMes());
      previstoPorCatMes
          .computeIfAbsent(c.getId(), k -> new HashMap<>())
          .merge(ym, dinheiro(o.getValorPrevisto()), BigDecimal::add);
    }

    for (Despesa d :
        despesas.findPagasParaRelatorioNoPeriodo(inicio.atDay(1), fim.atEndOfMonth())) {
      Categoria c = d.getCategoria();
      nomesCategorias.putIfAbsent(c.getId(), c.getNome());
      LocalDate dataRef = d.getDataPagamento() != null ? d.getDataPagamento() : d.getCompetencia();
      YearMonth ym = YearMonth.from(dataRef);
      realizadoPorCatMes
          .computeIfAbsent(c.getId(), k -> new HashMap<>())
          .merge(ym, dinheiro(d.getValorLiquido()), BigDecimal::add);
    }

    Map<YearMonth, BigDecimal> totalPrevistoMes = new LinkedHashMap<>();
    Map<YearMonth, BigDecimal> totalRealizadoMes = new LinkedHashMap<>();
    for (YearMonth ym : meses) {
      totalPrevistoMes.put(ym, zero());
      totalRealizadoMes.put(ym, zero());
    }

    List<LinhaPrevistoRealizado> linhas = new ArrayList<>();
    BigDecimal totalPrevisto = zero();
    BigDecimal totalRealizado = zero();

    for (Map.Entry<Long, String> entry : nomesCategorias.entrySet()) {
      Long catId = entry.getKey();
      String catNome = entry.getValue();
      Map<YearMonth, BigDecimal> mapPrev = previstoPorCatMes.getOrDefault(catId, Map.of());
      Map<YearMonth, BigDecimal> mapReal = realizadoPorCatMes.getOrDefault(catId, Map.of());

      List<CelulaMesPrevistoRealizado> celulas = new ArrayList<>(meses.size());
      BigDecimal somaPrev = zero();
      BigDecimal somaReal = zero();

      for (YearMonth ym : meses) {
        BigDecimal prev = dinheiro(mapPrev.get(ym));
        BigDecimal real = dinheiro(mapReal.get(ym));
        BigDecimal diff = real.subtract(prev);
        celulas.add(
            new CelulaMesPrevistoRealizado(
                ym, prev, real, diff, percentual(real, prev), acima(real, prev)));
        somaPrev = somaPrev.add(prev);
        somaReal = somaReal.add(real);
        totalPrevistoMes.merge(ym, prev, BigDecimal::add);
        totalRealizadoMes.merge(ym, real, BigDecimal::add);
      }

      if (somaPrev.signum() == 0 && somaReal.signum() == 0) {
        continue;
      }

      BigDecimal diff = somaReal.subtract(somaPrev);
      linhas.add(
          new LinhaPrevistoRealizado(
              catId,
              catNome,
              somaPrev,
              somaReal,
              diff,
              percentual(somaReal, somaPrev),
              acima(somaReal, somaPrev),
              celulas));
      totalPrevisto = totalPrevisto.add(somaPrev);
      totalRealizado = totalRealizado.add(somaReal);
    }

    linhas.sort(
        Comparator.comparing(LinhaPrevistoRealizado::realizado)
            .reversed()
            .thenComparing(LinhaPrevistoRealizado::previsto, Comparator.reverseOrder())
            .thenComparing(LinhaPrevistoRealizado::categoriaNome));

    List<ResumoMesPrevistoRealizado> resumosMensais = new ArrayList<>(meses.size());
    for (YearMonth ym : meses) {
      BigDecimal prev = totalPrevistoMes.get(ym);
      BigDecimal real = totalRealizadoMes.get(ym);
      BigDecimal diff = real.subtract(prev);
      resumosMensais.add(
          new ResumoMesPrevistoRealizado(
              ym, prev, real, diff, percentual(real, prev), acima(real, prev)));
    }

    BigDecimal totalDiferenca = totalRealizado.subtract(totalPrevisto);
    return new RelatorioPrevistoRealizado(
        inicio,
        fim,
        meses,
        linhas,
        resumosMensais,
        totalPrevisto,
        totalRealizado,
        totalDiferenca,
        percentual(totalRealizado, totalPrevisto));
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

  private static BigDecimal percentual(BigDecimal realizado, BigDecimal previsto) {
    if (previsto.signum() <= 0) {
      return null;
    }
    return realizado.multiply(CEM).divide(previsto, 1, RoundingMode.HALF_EVEN);
  }

  private static boolean acima(BigDecimal realizado, BigDecimal previsto) {
    return previsto.signum() > 0 && realizado.compareTo(previsto) > 0;
  }

  private static BigDecimal zero() {
    return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
  }

  private static BigDecimal dinheiro(BigDecimal valor) {
    return valor == null ? zero() : valor.setScale(2, RoundingMode.HALF_EVEN);
  }
}
