package br.com.condominio.financeiro.relatorio;

import br.com.condominio.financeiro.cadastro.contrato.Contrato;
import br.com.condominio.financeiro.cadastro.contrato.ContratoRepository;
import br.com.condominio.financeiro.cadastro.contrato.SituacaoContrato;
import br.com.condominio.financeiro.comum.Formatadores;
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
 * Relatório de gasto por fornecedor em 12 meses e acompanhamento de contratos (valor de referência,
 * reajustes observados x registrados e parcelas restantes) (FIN-065).
 */
@Service
public class FornecedoresContratosService {

  private static final BigDecimal CEM = new BigDecimal("100");
  private static final BigDecimal LIMIAR_VARIACAO_PERCENTUAL = new BigDecimal("0.5");

  private final DespesaRepository despesas;
  private final ContratoRepository contratos;
  private final VerificadorPerfil verificador;
  private final Formatadores fmt;

  public FornecedoresContratosService(
      DespesaRepository despesas,
      ContratoRepository contratos,
      VerificadorPerfil verificador,
      Formatadores fmt) {
    this.despesas = despesas;
    this.contratos = contratos;
    this.verificador = verificador;
    this.fmt = fmt;
  }

  /** Gera o relatório considerando a janela de 12 meses terminando em {@code mesFim}. */
  @Transactional(readOnly = true)
  public RelatorioFornecedoresContratos gerar(YearMonth mesFim) {
    verificador.exigirAcao(Acao.VER_RELATORIOS);
    YearMonth inicio = mesFim.minusMonths(11);
    List<Despesa> pagas =
        despesas.findPagasDetalhadasNoPeriodo(inicio.atDay(1), mesFim.atEndOfMonth());

    Map<Long, AcumuladorFornecedor> porFornecedor = new LinkedHashMap<>();
    BigDecimal totalGeral = zero();
    for (Despesa d : pagas) {
      Long fornId = d.getFornecedor().getId();
      String fornNome = d.getFornecedor().getNome();
      BigDecimal liquido = dinheiro(d.getValorLiquido());
      BigDecimal bruto = dinheiro(d.getValorTotal());
      porFornecedor
          .computeIfAbsent(fornId, k -> new AcumuladorFornecedor(fornId, fornNome))
          .somar(liquido, bruto);
      totalGeral = totalGeral.add(liquido);
    }

    BigDecimal totalFinal = totalGeral;
    List<GastoFornecedor> listaFornecedores =
        porFornecedor.values().stream()
            .map(a ->
                new GastoFornecedor(
                    a.id,
                    a.nome,
                    a.quantidade,
                    a.liquido,
                    a.bruto,
                    percentual(a.liquido, totalFinal)))
            .sorted(
                Comparator.comparing(GastoFornecedor::totalLiquido)
                    .reversed()
                    .thenComparing(GastoFornecedor::fornecedorNome))
            .toList();

    List<ResumoContratoRelatorio> listaContratos = resumirContratos(false);
    return new RelatorioFornecedoresContratos(
        inicio, mesFim, totalFinal, listaFornecedores, listaContratos);
  }

  /** Contratos vigentes sem exigência de perfil, reutilizado pelo painel público (FIN-067). */
  @Transactional(readOnly = true)
  public List<ResumoContratoRelatorio> listarContratosVigentesSemPerfil() {
    return resumirContratos(true);
  }

  private List<ResumoContratoRelatorio> resumirContratos(boolean apenasVigentes) {
    List<Contrato> todos = contratos.findTodosDetalhados();
    Map<Long, List<Despesa>> despesasPorContrato = new HashMap<>();
    for (Despesa d : despesas.findPagasDeContratosOrdenadasCronologicamente()) {
      despesasPorContrato.computeIfAbsent(d.getContrato().getId(), k -> new ArrayList<>()).add(d);
    }

    List<ResumoContratoRelatorio> resumos = new ArrayList<>();
    for (Contrato c : todos) {
      if (apenasVigentes && c.getSituacao() != SituacaoContrato.VIGENTE) {
        continue;
      }
      List<Despesa> historico = despesasPorContrato.getOrDefault(c.getId(), List.of());
      resumos.add(montarResumoContrato(c, historico));
    }
    return resumos;
  }

  private ResumoContratoRelatorio montarResumoContrato(Contrato c, List<Despesa> historicoAsc) {
    BigDecimal reajusteAnterior = null;
    BigDecimal reajusteAtual = null;
    BigDecimal reajustePercentual = null;
    LocalDate reajusteCompetencia = null;

    if (!c.isPagamentoEmPartes()) {
      BigDecimal anterior = null;
      for (Despesa d : historicoAsc) {
        BigDecimal atual = dinheiro(d.getValorTotal());
        if (anterior != null && anterior.signum() > 0 && atual.compareTo(anterior) > 0) {
          BigDecimal pct =
              atual.subtract(anterior).multiply(CEM).divide(anterior, 1, RoundingMode.HALF_EVEN);
          if (pct.compareTo(LIMIAR_VARIACAO_PERCENTUAL) >= 0) {
            reajusteAnterior = anterior;
            reajusteAtual = atual;
            reajustePercentual = pct;
            reajusteCompetencia = d.getCompetencia();
          }
        }
        anterior = atual;
      }
    }

    String observadoTexto;
    if (reajustePercentual != null) {
      observadoTexto =
          fmt.dinheiro(reajusteAnterior)
              + " → "
              + fmt.dinheiro(reajusteAtual)
              + " (+"
              + fmt.percentual(reajustePercentual)
              + (reajusteCompetencia != null ? " em " + fmt.competencia(reajusteCompetencia) : "")
              + ")";
    } else {
      observadoTexto = "Sem reajuste observado";
    }

    boolean temRegistro =
        (c.getIndiceReajuste() != null && !c.getIndiceReajuste().isBlank())
            || c.getDataBaseReajuste() != null;
    String registradoTexto = montarTextoRegistrado(c);
    boolean semRegistro = reajustePercentual != null && !temRegistro;

    Integer pagas = null;
    Integer restantes = null;
    if (c.getParcelasTotais() != null && c.getParcelasTotais() > 0) {
      int maior = historicoAsc.stream().mapToInt(Despesa::getParcela).max().orElse(0);
      pagas = maior;
      restantes = Math.max(0, c.getParcelasTotais() - maior);
    }

    return new ResumoContratoRelatorio(
        c.getId(),
        c.getFornecedor().getNome(),
        c.getObjeto(),
        c.getCategoria().getNome(),
        c.getSituacao(),
        c.getValorMensalReferencia() == null ? null : dinheiro(c.getValorMensalReferencia()),
        reajusteAnterior,
        reajusteAtual,
        reajustePercentual,
        reajusteCompetencia,
        observadoTexto,
        registradoTexto,
        semRegistro,
        pagas,
        c.getParcelasTotais(),
        restantes);
  }

  private String montarTextoRegistrado(Contrato c) {
    List<String> partes = new ArrayList<>();
    if (c.getIndiceReajuste() != null && !c.getIndiceReajuste().isBlank()) {
      partes.add(c.getIndiceReajuste().trim());
    }
    if (c.getDataBaseReajuste() != null) {
      partes.add("data-base " + fmt.data(c.getDataBaseReajuste()));
    }
    return partes.isEmpty() ? "Sem registro no contrato" : String.join(" · ", partes);
  }

  private static BigDecimal percentual(BigDecimal parte, BigDecimal total) {
    if (total.signum() <= 0) {
      return BigDecimal.ZERO.setScale(1, RoundingMode.HALF_EVEN);
    }
    return parte.multiply(CEM).divide(total, 1, RoundingMode.HALF_EVEN);
  }

  private static BigDecimal zero() {
    return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
  }

  private static BigDecimal dinheiro(BigDecimal valor) {
    return valor == null ? zero() : valor.setScale(2, RoundingMode.HALF_EVEN);
  }

  private static final class AcumuladorFornecedor {
    final Long id;
    final String nome;
    int quantidade;
    BigDecimal liquido = zero();
    BigDecimal bruto = zero();

    AcumuladorFornecedor(Long id, String nome) {
      this.id = id;
      this.nome = nome;
    }

    void somar(BigDecimal valLiquido, BigDecimal valBruto) {
      this.quantidade++;
      this.liquido = this.liquido.add(valLiquido);
      this.bruto = this.bruto.add(valBruto);
    }
  }
}
