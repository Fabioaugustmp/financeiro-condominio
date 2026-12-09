package br.com.condominio.financeiro.despesa;

import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.conta.Conta;
import br.com.condominio.financeiro.cadastro.contrato.Contrato;
import br.com.condominio.financeiro.cadastro.fornecedor.Fornecedor;
import br.com.condominio.financeiro.comum.BaseEntity;
import br.com.condominio.financeiro.usuario.Usuario;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import org.hibernate.envers.Audited;

/** Despesa do condomínio (ESPECIFICACAO, seção 2). {@code valorTotal} é calculado no serviço. */
@Entity
@Table(name = "despesa")
@Audited
public class Despesa extends BaseEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "despesa_seq")
  @SequenceGenerator(name = "despesa_seq", sequenceName = "despesa_seq", allocationSize = 50)
  private Long id;

  @Column(nullable = false, unique = true, length = 20)
  private String codigo;

  @Column(name = "data_lancamento", nullable = false)
  private LocalDate dataLancamento;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "lancado_por_id")
  private Usuario lancadoPor;

  @ManyToOne(optional = false)
  @JoinColumn(name = "fornecedor_id", nullable = false)
  private Fornecedor fornecedor;

  @ManyToOne(optional = false)
  @JoinColumn(name = "categoria_id", nullable = false)
  private Categoria categoria;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "contrato_id")
  private Contrato contrato;

  @Column(nullable = false, length = 500)
  private String descricao;

  /** Sempre o dia 1 do mês de referência. */
  @Column(nullable = false)
  private LocalDate competencia;

  @Column(name = "nf_numero", length = 255)
  private String nfNumero;

  @Column(name = "nf_data")
  private LocalDate nfData;

  @Column(nullable = false)
  private int parcela;

  @Column(name = "total_parcelas", nullable = false)
  private int totalParcelas;

  private LocalDate vencimento;

  @Column(name = "data_pagamento")
  private LocalDate dataPagamento;

  /** Preserva o texto original quando a data da planilha migrada era inválida (ACHADOS.md). */
  @Column(name = "data_pagamento_original", length = 40)
  private String dataPagamentoOriginal;

  @Enumerated(EnumType.STRING)
  @Column(name = "forma_pagamento", nullable = false, length = 30)
  private FormaPagamento formaPagamento;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "conta_id")
  private Conta conta;

  @Enumerated(EnumType.STRING)
  @Column(name = "origem_recurso", nullable = false, length = 30)
  private OrigemRecurso origemRecurso;

  @Column(name = "valor_liquido", nullable = false, precision = 14, scale = 2)
  private BigDecimal valorLiquido;

  @Column(name = "iss_retido", nullable = false, precision = 14, scale = 2)
  private BigDecimal issRetido;

  @Column(name = "federal_retido", nullable = false, precision = 14, scale = 2)
  private BigDecimal federalRetido;

  @Column(name = "valor_total", nullable = false, precision = 14, scale = 2)
  private BigDecimal valorTotal;

  @Enumerated(EnumType.STRING)
  @Column(name = "tipo_gasto", nullable = false, length = 20)
  private TipoGasto tipoGasto;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private StatusDespesa status;

  @Column(name = "motivo_cancelamento", columnDefinition = "text")
  private String motivoCancelamento;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "estorno_de_id")
  private Despesa estornoDe;

  @Column(name = "achados_migracao", columnDefinition = "text")
  private String achadosMigracao;

  @Column(name = "valor_total_planilha_antiga", precision = 14, scale = 2)
  private BigDecimal valorTotalPlanilhaAntiga;

  @Column(name = "justificativa_valor", columnDefinition = "text")
  private String justificativaValor;

  @Column(name = "transferencia_migrada", nullable = false)
  private boolean transferenciaMigrada;

  protected Despesa() {
    // exigido pelo JPA
  }

  public static Despesa nova(
      String codigo,
      LocalDate dataLancamento,
      Usuario lancadoPor,
      Fornecedor fornecedor,
      Categoria categoria,
      Contrato contrato,
      Conta conta,
      DespesaDados dados,
      BigDecimal valorTotalCalculado,
      StatusDespesa status) {
    Despesa d = new Despesa();
    d.codigo = codigo;
    d.dataLancamento = dataLancamento;
    d.lancadoPor = lancadoPor;
    d.fornecedor = fornecedor;
    d.categoria = categoria;
    d.contrato = contrato;
    d.conta = conta;
    d.descricao = dados.descricao().trim();
    d.competencia = dados.competencia().withDayOfMonth(1);
    d.nfNumero = normalizarOpcional(dados.nfNumero());
    d.nfData = dados.nfData();
    d.parcela = dados.parcela();
    d.totalParcelas = dados.totalParcelas();
    d.vencimento = dados.vencimento();
    d.dataPagamento = dados.dataPagamento();
    d.formaPagamento = dados.formaPagamento();
    d.origemRecurso = dados.origemRecurso();
    d.valorLiquido = dinheiro(dados.valorLiquido());
    d.issRetido = dinheiroOuZero(dados.issRetido());
    d.federalRetido = dinheiroOuZero(dados.federalRetido());
    d.valorTotal = dinheiro(valorTotalCalculado);
    d.tipoGasto = dados.tipoGasto();
    d.status = status;
    d.justificativaValor = normalizarOpcional(dados.justificativaValor());
    d.transferenciaMigrada = false;
    return d;
  }

  /** Fábrica para linhas vindas da migração histórica ({@code dados/despesas_migradas.csv}). */
  public static Despesa migrada(
      String codigo,
      LocalDate dataLancamento,
      Fornecedor fornecedor,
      Categoria categoria,
      Contrato contrato,
      Conta conta,
      DespesaDados dados,
      BigDecimal valorTotalCalculado,
      String dataPagamentoOriginal,
      String achadosMigracao,
      BigDecimal valorTotalPlanilhaAntiga,
      boolean transferenciaMigrada) {
    Despesa d =
        nova(
            codigo,
            dataLancamento,
            null,
            fornecedor,
            categoria,
            contrato,
            conta,
            dados,
            valorTotalCalculado,
            StatusDespesa.MIGRADA);
    d.dataPagamentoOriginal = normalizarOpcional(dataPagamentoOriginal);
    d.achadosMigracao = normalizarOpcional(achadosMigracao);
    d.valorTotalPlanilhaAntiga =
        valorTotalPlanilhaAntiga == null ? null : dinheiro(valorTotalPlanilhaAntiga);
    d.transferenciaMigrada = transferenciaMigrada;
    return d;
  }

  /** Fábrica para despesa negativa de estorno de uma despesa de mês fechado (FIN-058). */
  public static Despesa estorno(
      String codigo,
      LocalDate dataLancamento,
      Usuario lancadoPor,
      Despesa original,
      LocalDate competenciaAberta,
      String motivo) {
    Despesa d = new Despesa();
    d.codigo = codigo;
    d.dataLancamento = dataLancamento;
    d.lancadoPor = lancadoPor;
    d.fornecedor = original.getFornecedor();
    d.categoria = original.getCategoria();
    d.contrato = null;
    d.conta = original.getConta();
    String desc = "ESTORNO DE " + original.getCodigo() + ": " + motivo.trim();
    d.descricao = desc.length() <= 500 ? desc : desc.substring(0, 500);
    d.competencia = competenciaAberta.withDayOfMonth(1);
    d.nfNumero = null;
    d.nfData = original.getNfData();
    d.parcela = original.getParcela();
    d.totalParcelas = original.getTotalParcelas();
    d.vencimento = dataLancamento;
    d.dataPagamento = null;
    d.formaPagamento = original.getFormaPagamento();
    d.origemRecurso = original.getOrigemRecurso();
    d.valorLiquido = dinheiro(original.getValorLiquido().negate());
    d.issRetido = dinheiro(original.getIssRetido().negate());
    d.federalRetido = dinheiro(original.getFederalRetido().negate());
    d.valorTotal = dinheiro(original.getValorTotal().negate());
    d.tipoGasto = original.getTipoGasto();
    d.status = StatusDespesa.LANCADA;
    d.estornoDe = original;
    d.transferenciaMigrada = false;
    return d;
  }

  public boolean isEstorno() {
    return estornoDe != null;
  }

  public void cancelar(String motivo) {
    this.status = StatusDespesa.CANCELADA;
    this.motivoCancelamento = motivo.trim();
  }

  public void marcarAprovada() {
    this.status = StatusDespesa.APROVADA;
  }

  public void marcarRecusada() {
    this.status = StatusDespesa.RECUSADA;
  }

  public void marcarPaga(LocalDate dataPagamento, Conta conta) {
    this.dataPagamento = dataPagamento;
    this.conta = conta;
    this.status = StatusDespesa.PAGA;
  }

  public void marcarConciliada() {
    if (this.status == StatusDespesa.PAGA) {
      this.status = StatusDespesa.CONCILIADA;
    }
  }

  public void alterar(
      Fornecedor fornecedor,
      Categoria categoria,
      Contrato contrato,
      Conta conta,
      DespesaDados dados,
      BigDecimal valorTotalCalculado) {
    this.fornecedor = fornecedor;
    this.categoria = categoria;
    this.contrato = contrato;
    this.conta = conta;
    this.descricao = dados.descricao().trim();
    this.competencia = dados.competencia().withDayOfMonth(1);
    this.nfNumero = normalizarOpcional(dados.nfNumero());
    this.nfData = dados.nfData();
    this.parcela = dados.parcela();
    this.totalParcelas = dados.totalParcelas();
    this.vencimento = dados.vencimento();
    this.dataPagamento = dados.dataPagamento();
    this.formaPagamento = dados.formaPagamento();
    this.origemRecurso = dados.origemRecurso();
    this.valorLiquido = dinheiro(dados.valorLiquido());
    this.issRetido = dinheiroOuZero(dados.issRetido());
    this.federalRetido = dinheiroOuZero(dados.federalRetido());
    this.valorTotal = dinheiro(valorTotalCalculado);
    this.tipoGasto = dados.tipoGasto();
    this.justificativaValor = normalizarOpcional(dados.justificativaValor());
  }

  private static BigDecimal dinheiro(BigDecimal valor) {
    return valor.setScale(2, RoundingMode.HALF_EVEN);
  }

  private static BigDecimal dinheiroOuZero(BigDecimal valor) {
    return valor == null ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN) : dinheiro(valor);
  }

  private static String normalizarOpcional(String texto) {
    return texto == null || texto.isBlank() ? null : texto.trim();
  }

  public Long getId() {
    return id;
  }

  public String getCodigo() {
    return codigo;
  }

  public LocalDate getDataLancamento() {
    return dataLancamento;
  }

  public Usuario getLancadoPor() {
    return lancadoPor;
  }

  public Fornecedor getFornecedor() {
    return fornecedor;
  }

  public Categoria getCategoria() {
    return categoria;
  }

  public Contrato getContrato() {
    return contrato;
  }

  public String getDescricao() {
    return descricao;
  }

  public LocalDate getCompetencia() {
    return competencia;
  }

  public String getNfNumero() {
    return nfNumero;
  }

  public LocalDate getNfData() {
    return nfData;
  }

  public int getParcela() {
    return parcela;
  }

  public int getTotalParcelas() {
    return totalParcelas;
  }

  public LocalDate getVencimento() {
    return vencimento;
  }

  public LocalDate getDataPagamento() {
    return dataPagamento;
  }

  public String getDataPagamentoOriginal() {
    return dataPagamentoOriginal;
  }

  public FormaPagamento getFormaPagamento() {
    return formaPagamento;
  }

  public Conta getConta() {
    return conta;
  }

  public OrigemRecurso getOrigemRecurso() {
    return origemRecurso;
  }

  public BigDecimal getValorLiquido() {
    return valorLiquido;
  }

  public BigDecimal getIssRetido() {
    return issRetido;
  }

  public BigDecimal getFederalRetido() {
    return federalRetido;
  }

  public BigDecimal getValorTotal() {
    return valorTotal;
  }

  public TipoGasto getTipoGasto() {
    return tipoGasto;
  }

  public StatusDespesa getStatus() {
    return status;
  }

  public String getMotivoCancelamento() {
    return motivoCancelamento;
  }

  public Despesa getEstornoDe() {
    return estornoDe;
  }

  public String getAchadosMigracao() {
    return achadosMigracao;
  }

  public BigDecimal getValorTotalPlanilhaAntiga() {
    return valorTotalPlanilhaAntiga;
  }

  public String getJustificativaValor() {
    return justificativaValor;
  }

  public boolean isTransferenciaMigrada() {
    return transferenciaMigrada;
  }
}
