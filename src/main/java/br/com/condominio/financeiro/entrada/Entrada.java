package br.com.condominio.financeiro.entrada;

import br.com.condominio.financeiro.cadastro.conta.Conta;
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
 * Entrada financeira do condomínio (FIN-046). {@link OrigemEntrada#GARANTIDORA_ADIANTAMENTO} é
 * destacado como dívida nos relatórios, não como receita.
 */
@Entity
@Table(name = "entrada")
@Audited
public class Entrada extends BaseEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "entrada_seq")
  @SequenceGenerator(name = "entrada_seq", sequenceName = "entrada_seq", allocationSize = 50)
  private Long id;

  @Column(nullable = false, unique = true, length = 20)
  private String codigo;

  @Column(nullable = false)
  private LocalDate data;

  @ManyToOne(optional = false)
  @JoinColumn(name = "conta_id", nullable = false)
  private Conta conta;

  @Column(nullable = false, length = 200)
  private String pagante;

  @Enumerated(EnumType.STRING)
  @Column(name = "forma_recebimento", nullable = false, length = 20)
  private FormaRecebimento formaRecebimento;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 40)
  private OrigemEntrada origem;

  @Column(nullable = false, length = 500)
  private String descricao;

  @Column(nullable = false, precision = 14, scale = 2)
  private BigDecimal valor;

  @Column(nullable = false)
  private LocalDate competencia;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private StatusEntrada status;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "lancado_por_id")
  private Usuario lancadoPor;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "estorno_de_id")
  private Entrada estornoDe;

  protected Entrada() {
    // exigido pelo JPA
  }

  public static Entrada nova(String codigo, Conta conta, Usuario lancadoPor, EntradaDados dados) {
    Entrada e = new Entrada();
    e.codigo = codigo;
    e.lancadoPor = lancadoPor;
    e.status = StatusEntrada.LANCADA;
    e.alterar(conta, dados);
    return e;
  }

  public static Entrada estorno(
      String codigo,
      LocalDate data,
      LocalDate competenciaAberta,
      Usuario lancadoPor,
      Entrada original,
      String motivo) {
    Entrada e = new Entrada();
    e.codigo = codigo;
    e.data = data;
    e.conta = original.getConta();
    e.pagante = original.getPagante();
    e.formaRecebimento = original.getFormaRecebimento();
    e.origem = original.getOrigem();
    String desc = "ESTORNO DE " + original.getCodigo() + ": " + motivo.trim();
    e.descricao = desc.length() <= 500 ? desc : desc.substring(0, 500);
    e.valor = original.getValor().negate().setScale(2, RoundingMode.HALF_EVEN);
    e.competencia = competenciaAberta.withDayOfMonth(1);
    e.status = StatusEntrada.LANCADA;
    e.lancadoPor = lancadoPor;
    e.estornoDe = original;
    return e;
  }

  public boolean isEstorno() {
    return estornoDe != null;
  }

  public Entrada getEstornoDe() {
    return estornoDe;
  }

  public void alterar(Conta conta, EntradaDados dados) {
    this.data = dados.data();
    this.conta = conta;
    this.pagante = dados.pagante().trim();
    this.formaRecebimento = dados.formaRecebimento();
    this.origem = dados.origem();
    this.descricao = dados.descricao().trim();
    this.valor = dados.valor().setScale(2, RoundingMode.HALF_EVEN);
    this.competencia = dados.competencia().withDayOfMonth(1);
  }

  public void marcarConciliada() {
    this.status = StatusEntrada.CONCILIADA;
  }

  public boolean isDivida() {
    return origem != null && origem.isDivida();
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

  public Conta getConta() {
    return conta;
  }

  public String getPagante() {
    return pagante;
  }

  public FormaRecebimento getFormaRecebimento() {
    return formaRecebimento;
  }

  public OrigemEntrada getOrigem() {
    return origem;
  }

  public String getDescricao() {
    return descricao;
  }

  public BigDecimal getValor() {
    return valor;
  }

  public LocalDate getCompetencia() {
    return competencia;
  }

  public StatusEntrada getStatus() {
    return status;
  }

  public Usuario getLancadoPor() {
    return lancadoPor;
  }
}
