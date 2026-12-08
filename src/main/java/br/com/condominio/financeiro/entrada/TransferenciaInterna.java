package br.com.condominio.financeiro.entrada;

import br.com.condominio.financeiro.cadastro.conta.Conta;
import br.com.condominio.financeiro.cadastro.conta.TipoConta;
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

/**
 * Transferência interna entre duas contas do condomínio (FIN-047). Aplicação e resgate do fundo de
 * reserva e repasses para a conta Mercado Pago usam este registro, nunca {@code Despesa}.
 */
@Entity
@Table(name = "transferencia_interna")
@Audited
public class TransferenciaInterna extends BaseEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "transferencia_interna_seq")
  @SequenceGenerator(
      name = "transferencia_interna_seq",
      sequenceName = "transferencia_interna_seq",
      allocationSize = 50)
  private Long id;

  @Column(nullable = false, unique = true, length = 20)
  private String codigo;

  @Column(nullable = false)
  private LocalDate data;

  @Column(nullable = false)
  private LocalDate competencia;

  @ManyToOne(optional = false)
  @JoinColumn(name = "conta_origem_id", nullable = false)
  private Conta contaOrigem;

  @ManyToOne(optional = false)
  @JoinColumn(name = "conta_destino_id", nullable = false)
  private Conta contaDestino;

  @Column(nullable = false, precision = 14, scale = 2)
  private BigDecimal valor;

  @Column(nullable = false, precision = 14, scale = 2)
  private BigDecimal tarifa;

  @Column(nullable = false, length = 500)
  private String motivo;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private StatusEntrada status;

  @Column(name = "origem_migracao_codigo", unique = true, length = 20)
  private String origemMigracaoCodigo;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "lancado_por_id")
  private Usuario lancadoPor;

  protected TransferenciaInterna() {
    // exigido pelo JPA
  }

  public static TransferenciaInterna nova(
      String codigo,
      Conta contaOrigem,
      Conta contaDestino,
      Usuario lancadoPor,
      TransferenciaDados dados,
      String origemMigracaoCodigo) {
    TransferenciaInterna t = new TransferenciaInterna();
    t.codigo = codigo;
    t.data = dados.data();
    t.competencia = dados.competencia().withDayOfMonth(1);
    t.contaOrigem = contaOrigem;
    t.contaDestino = contaDestino;
    t.valor = dados.valor().setScale(2, RoundingMode.HALF_EVEN);
    t.tarifa =
        dados.tarifa() == null
            ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN)
            : dados.tarifa().setScale(2, RoundingMode.HALF_EVEN);
    t.motivo = dados.motivo().trim();
    t.status = StatusEntrada.LANCADA;
    t.origemMigracaoCodigo =
        origemMigracaoCodigo == null || origemMigracaoCodigo.isBlank()
            ? null
            : origemMigracaoCodigo.trim();
    t.lancadoPor = lancadoPor;
    return t;
  }

  public void marcarConciliada() {
    this.status = StatusEntrada.CONCILIADA;
  }

  public BigDecimal valorBruto() {
    return valor.add(tarifa).setScale(2, RoundingMode.HALF_EVEN);
  }

  public boolean envolveFundoReserva() {
    return (contaOrigem.getTipo() == TipoConta.CORRENTE
            && contaDestino.getTipo() == TipoConta.APLICACAO_FUNDO_RESERVA)
        || (contaOrigem.getTipo() == TipoConta.APLICACAO_FUNDO_RESERVA
            && contaDestino.getTipo() == TipoConta.CORRENTE);
  }

  public boolean isAplicacaoFundo() {
    return contaOrigem.getTipo() == TipoConta.CORRENTE
        && contaDestino.getTipo() == TipoConta.APLICACAO_FUNDO_RESERVA;
  }

  public boolean isResgateFundo() {
    return contaOrigem.getTipo() == TipoConta.APLICACAO_FUNDO_RESERVA
        && contaDestino.getTipo() == TipoConta.CORRENTE;
  }

  public Long getId() {
    return id;
  }

  public String getCodigo() {
    return codigo;
  }

  public LocalDate getData() {
    return data;
  }

  public LocalDate getCompetencia() {
    return competencia;
  }

  public Conta getContaOrigem() {
    return contaOrigem;
  }

  public Conta getContaDestino() {
    return contaDestino;
  }

  public BigDecimal getValor() {
    return valor;
  }

  public BigDecimal getTarifa() {
    return tarifa;
  }

  public String getMotivo() {
    return motivo;
  }

  public StatusEntrada getStatus() {
    return status;
  }

  public String getOrigemMigracaoCodigo() {
    return origemMigracaoCodigo;
  }

  public Usuario getLancadoPor() {
    return lancadoPor;
  }
}
