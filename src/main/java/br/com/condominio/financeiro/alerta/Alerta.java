package br.com.condominio.financeiro.alerta;

import br.com.condominio.financeiro.comum.BaseEntity;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.usuario.Usuario;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import org.hibernate.envers.Audited;

/**
 * Alerta gerado automaticamente pelos serviços ao avaliar uma despesa (ESPECIFICACAO, seção 2).
 * Nunca é editado nem apagado à mão; apenas respondido.
 */
@Entity
@Table(name = "alerta")
@Audited
public class Alerta extends BaseEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "alerta_seq")
  @SequenceGenerator(name = "alerta_seq", sequenceName = "alerta_seq", allocationSize = 50)
  private Long id;

  @ManyToOne(optional = false, fetch = FetchType.LAZY)
  @JoinColumn(name = "despesa_id", nullable = false)
  private Despesa despesa;

  @Column(nullable = false, length = 20)
  private String regra;

  @Column(nullable = false, columnDefinition = "text")
  private String mensagem;

  @Column(columnDefinition = "text")
  private String resposta;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "respondido_por_id")
  private Usuario respondidoPor;

  @Column(name = "respondido_em")
  private OffsetDateTime respondidoEm;

  protected Alerta() {
    // exigido pelo JPA
  }

  public static Alerta novo(Despesa despesa, String regra, String mensagem) {
    Alerta alerta = new Alerta();
    alerta.despesa = despesa;
    alerta.regra = regra.trim();
    alerta.mensagem = mensagem.trim();
    return alerta;
  }

  public void responder(String resposta, Usuario autor, OffsetDateTime quando) {
    this.resposta = resposta.trim();
    this.respondidoPor = autor;
    this.respondidoEm = quando;
  }

  public boolean isRespondido() {
    return respondidoEm != null;
  }

  public Long getId() {
    return id;
  }

  public Despesa getDespesa() {
    return despesa;
  }

  public String getRegra() {
    return regra;
  }

  public String getMensagem() {
    return mensagem;
  }

  public String getResposta() {
    return resposta;
  }

  public Usuario getRespondidoPor() {
    return respondidoPor;
  }

  public OffsetDateTime getRespondidoEm() {
    return respondidoEm;
  }
}
