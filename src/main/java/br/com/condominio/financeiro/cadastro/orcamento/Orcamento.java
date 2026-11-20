package br.com.condominio.financeiro.cadastro.orcamento;

import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.comum.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.hibernate.envers.Audited;

/** Valor previsto de uma categoria num mês. Único por ano, categoria e mês. */
@Entity
@Table(name = "orcamento")
@Audited
public class Orcamento extends BaseEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "orcamento_seq")
  @SequenceGenerator(name = "orcamento_seq", sequenceName = "orcamento_seq", allocationSize = 50)
  private Long id;

  @Column(nullable = false)
  private int ano;

  @ManyToOne(optional = false)
  @JoinColumn(name = "categoria_id", nullable = false)
  private Categoria categoria;

  @Column(nullable = false)
  private int mes;

  @Column(name = "valor_previsto", nullable = false, precision = 14, scale = 2)
  private BigDecimal valorPrevisto;

  protected Orcamento() {
    // exigido pelo JPA
  }

  public static Orcamento novo(int ano, Categoria categoria, int mes, BigDecimal valor) {
    Orcamento orcamento = new Orcamento();
    orcamento.ano = ano;
    orcamento.categoria = categoria;
    orcamento.mes = mes;
    orcamento.valorPrevisto = valor.setScale(2, RoundingMode.HALF_EVEN);
    return orcamento;
  }

  public void alterarValor(BigDecimal valor) {
    this.valorPrevisto = valor.setScale(2, RoundingMode.HALF_EVEN);
  }

  public Long getId() {
    return id;
  }

  public int getAno() {
    return ano;
  }

  public Categoria getCategoria() {
    return categoria;
  }

  public int getMes() {
    return mes;
  }

  public BigDecimal getValorPrevisto() {
    return valorPrevisto;
  }
}
