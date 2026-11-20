package br.com.condominio.financeiro.cadastro.conta;

import br.com.condominio.financeiro.comum.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import org.hibernate.envers.Audited;

@Entity
@Table(name = "conta")
@Audited
public class Conta extends BaseEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "conta_seq")
  @SequenceGenerator(name = "conta_seq", sequenceName = "conta_seq", allocationSize = 50)
  private Long id;

  @Column(nullable = false, length = 120)
  private String nome;

  @Column(length = 80)
  private String banco;

  @Column(length = 20)
  private String agencia;

  @Column(length = 30)
  private String numero;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 30)
  private TipoConta tipo;

  @Column(name = "saldo_inicial", nullable = false, precision = 14, scale = 2)
  private BigDecimal saldoInicial;

  @Column(name = "data_saldo_inicial", nullable = false)
  private LocalDate dataSaldoInicial;

  protected Conta() {
    // exigido pelo JPA
  }

  public static Conta nova(ContaDados dados) {
    Conta conta = new Conta();
    conta.alterar(dados);
    return conta;
  }

  public void alterar(ContaDados dados) {
    this.nome = dados.nome().trim();
    this.banco = dados.banco();
    this.agencia = dados.agencia();
    this.numero = dados.numero();
    this.tipo = dados.tipo();
    this.saldoInicial = dados.saldoInicial().setScale(2, RoundingMode.HALF_EVEN);
    this.dataSaldoInicial = dados.dataSaldoInicial();
  }

  public Long getId() {
    return id;
  }

  public String getNome() {
    return nome;
  }

  public String getBanco() {
    return banco;
  }

  public String getAgencia() {
    return agencia;
  }

  public String getNumero() {
    return numero;
  }

  public TipoConta getTipo() {
    return tipo;
  }

  public BigDecimal getSaldoInicial() {
    return saldoInicial;
  }

  public LocalDate getDataSaldoInicial() {
    return dataSaldoInicial;
  }
}
