package br.com.condominio.financeiro.cadastro.alcada;

import br.com.condominio.financeiro.comum.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import org.hibernate.envers.Audited;

/**
 * Limites de aprovação. Uma linha por vigência: mudar a alçada cria outra linha, e a anterior fica
 * no histórico (ESPECIFICACAO, seção 2).
 */
@Entity
@Table(name = "alcada")
@Audited
public class Alcada extends BaseEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "alcada_seq")
  @SequenceGenerator(name = "alcada_seq", sequenceName = "alcada_seq", allocationSize = 50)
  private Long id;

  @Column(name = "limite_uma_aprovacao", nullable = false, precision = 14, scale = 2)
  private BigDecimal limiteUmaAprovacao;

  @Column(name = "limite_assembleia", nullable = false, precision = 14, scale = 2)
  private BigDecimal limiteAssembleia;

  @Column(name = "vigente_desde", nullable = false)
  private LocalDate vigenteDesde;

  @Column(name = "ata_chave", length = 100)
  private String ataChave;

  @Column(name = "ata_nome", length = 255)
  private String ataNome;

  protected Alcada() {
    // exigido pelo JPA
  }

  public static Alcada nova(
      BigDecimal limiteUmaAprovacao,
      BigDecimal limiteAssembleia,
      LocalDate vigenteDesde,
      String ataChave,
      String ataNome) {
    Alcada alcada = new Alcada();
    alcada.limiteUmaAprovacao = limiteUmaAprovacao.setScale(2, RoundingMode.HALF_EVEN);
    alcada.limiteAssembleia = limiteAssembleia.setScale(2, RoundingMode.HALF_EVEN);
    alcada.vigenteDesde = vigenteDesde;
    alcada.ataChave = ataChave;
    alcada.ataNome = ataNome;
    return alcada;
  }

  public Long getId() {
    return id;
  }

  public BigDecimal getLimiteUmaAprovacao() {
    return limiteUmaAprovacao;
  }

  public BigDecimal getLimiteAssembleia() {
    return limiteAssembleia;
  }

  public LocalDate getVigenteDesde() {
    return vigenteDesde;
  }

  public String getAtaChave() {
    return ataChave;
  }

  public String getAtaNome() {
    return ataNome;
  }
}
