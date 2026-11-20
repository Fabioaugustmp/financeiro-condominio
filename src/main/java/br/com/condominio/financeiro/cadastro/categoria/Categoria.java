package br.com.condominio.financeiro.cadastro.categoria;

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
import org.hibernate.envers.Audited;

@Entity
@Table(name = "categoria")
@Audited
public class Categoria extends BaseEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "categoria_seq")
  @SequenceGenerator(name = "categoria_seq", sequenceName = "categoria_seq", allocationSize = 50)
  private Long id;

  @Column(nullable = false, length = 120)
  private String nome;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private GrupoCategoria grupo;

  @Column(name = "permite_fundo_reserva", nullable = false)
  private boolean permiteFundoReserva;

  @Column(nullable = false)
  private boolean ativa;

  protected Categoria() {
    // exigido pelo JPA
  }

  public static Categoria nova(String nome, GrupoCategoria grupo, boolean permiteFundoReserva) {
    Categoria categoria = new Categoria();
    categoria.alterar(nome, grupo, permiteFundoReserva, true);
    return categoria;
  }

  public void alterar(
      String nome, GrupoCategoria grupo, boolean permiteFundoReserva, boolean ativa) {
    this.nome = nome.trim();
    this.grupo = grupo;
    this.permiteFundoReserva = permiteFundoReserva;
    this.ativa = ativa;
  }

  public Long getId() {
    return id;
  }

  public String getNome() {
    return nome;
  }

  public GrupoCategoria getGrupo() {
    return grupo;
  }

  public boolean isPermiteFundoReserva() {
    return permiteFundoReserva;
  }

  public boolean isAtiva() {
    return ativa;
  }
}
