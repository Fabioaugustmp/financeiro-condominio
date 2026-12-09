package br.com.condominio.financeiro.seguranca;

import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import java.util.Collection;
import java.util.List;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/** Principal autenticado do Spring Security associado a um {@link Usuario} do sistema (FIN-074). */
public class UsuarioAutenticado implements UserDetails {

  private final Long usuarioId;
  private final String email;
  private final String nome;
  private final Perfil perfil;
  private final String senhaHash;
  private final boolean ativo;

  public UsuarioAutenticado(Usuario usuario) {
    this.usuarioId = usuario.getId();
    this.email = usuario.getEmail();
    this.nome = usuario.getNome();
    this.perfil = usuario.getPerfil();
    this.senhaHash = usuario.getSenhaHash() == null ? "" : usuario.getSenhaHash();
    this.ativo = usuario.isAtivo();
  }

  public Long getUsuarioId() {
    return usuarioId;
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

  @Override
  public Collection<? extends GrantedAuthority> getAuthorities() {
    return List.of(new SimpleGrantedAuthority("ROLE_" + perfil.name()));
  }

  @Override
  public String getPassword() {
    return senhaHash;
  }

  @Override
  public String getUsername() {
    return email;
  }

  @Override
  public boolean isEnabled() {
    return ativo;
  }
}
