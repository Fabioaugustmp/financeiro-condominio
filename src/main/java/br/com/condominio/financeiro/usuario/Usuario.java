package br.com.condominio.financeiro.usuario;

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
import java.util.Locale;
import org.hibernate.envers.Audited;
import org.hibernate.envers.NotAudited;

@Entity
@Table(name = "usuario")
@Audited
public class Usuario extends BaseEntity {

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

  /** Hash BCrypt da senha (opcional quando o usuário usa apenas login Google). Nunca auditado. */
  @NotAudited
  @Column(name = "senha_hash", length = 100)
  private String senhaHash;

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

  public void alterarNome(String novoNome) {
    this.nome = novoNome;
  }

  /** Altera os dados. O e-mail volta a ser guardado em minúsculas. */
  public void alterar(String email, String nome, Perfil perfil, boolean ativo) {
    this.email = email.trim().toLowerCase(Locale.ROOT);
    this.nome = nome;
    this.perfil = perfil;
    this.ativo = ativo;
  }

  public void ativar() {
    this.ativo = true;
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

  public void definirSenhaHash(String senhaHash) {
    this.senhaHash = senhaHash == null || senhaHash.isBlank() ? null : senhaHash;
  }

  public String getSenhaHash() {
    return senhaHash;
  }

  public boolean temSenha() {
    return senhaHash != null && !senhaHash.isBlank();
  }
}
