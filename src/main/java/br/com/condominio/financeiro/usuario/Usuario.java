package br.com.condominio.financeiro.usuario;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.Locale;

@Entity
@Table(name = "usuario")
public class Usuario {

  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "usuario_seq")
  @SequenceGenerator(name = "usuario_seq", sequenceName = "usuario_seq", allocationSize = 50)
  private Long id;

  @Column(nullable = false, unique = true, length = 254)
  private String email;

  @Column(nullable = false, length = 120)
  private String nome;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private Perfil perfil;

  @Column(nullable = false)
  private boolean ativo;

  /** Preenchido pelo banco (DEFAULT now()); só leitura pelo JPA. */
  @Column(name = "criado_em", insertable = false, updatable = false)
  private OffsetDateTime criadoEm;

  protected Usuario() {
    // exigido pelo JPA
  }

  /** Novo usuário ativo. O e-mail é guardado em minúsculas, sem espaços. */
  public static Usuario novo(String email, String nome, Perfil perfil) {
    Usuario usuario = new Usuario();
    usuario.email = email.trim().toLowerCase(Locale.ROOT);
    usuario.nome = nome;
    usuario.perfil = perfil;
    usuario.ativo = true;
    return usuario;
  }

  /** Marca o usuário como inativo. A regra do último FINANCEIRO ativo fica no serviço (FIN-019). */
  public void desativar() {
    this.ativo = false;
  }

  public Long getId() {
    return id;
  }

  public String getEmail() {
    return email;
  }

  public String getNome() {
    return nome;
  }

  public Perfil getPerfil() {
    return perfil;
  }

  public boolean isAtivo() {
    return ativo;
  }

  public OffsetDateTime getCriadoEm() {
    return criadoEm;
  }
}
