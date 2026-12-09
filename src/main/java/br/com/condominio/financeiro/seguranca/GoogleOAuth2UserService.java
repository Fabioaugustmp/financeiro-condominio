package br.com.condominio.financeiro.seguranca;

import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Autenticação opcional via Google OAuth2/OIDC restrita aos e-mails cadastrados e ativos na tabela
 * {@code usuario} (FIN-074). Atribui {@code ROLE_<PERFIL>}; e-mail não cadastrado ou inativo gera
 * {@code acesso_nao_liberado}.
 */
@Service
public class GoogleOAuth2UserService implements OAuth2UserService<OAuth2UserRequest, OAuth2User> {

  static final String CODIGO_ACESSO_NAO_LIBERADO = "acesso_nao_liberado";

  private final UsuarioRepository usuarios;
  private final DefaultOAuth2UserService delegateOAuth2;
  private final OidcUserService delegateOidc;

  @Autowired
  public GoogleOAuth2UserService(UsuarioRepository usuarios) {
    this(usuarios, new DefaultOAuth2UserService(), new OidcUserService());
  }

  GoogleOAuth2UserService(
      UsuarioRepository usuarios,
      DefaultOAuth2UserService delegateOAuth2,
      OidcUserService delegateOidc) {
    this.usuarios = usuarios;
    this.delegateOAuth2 = delegateOAuth2;
    this.delegateOidc = delegateOidc;
  }

  @Override
  @Transactional(readOnly = true)
  public OAuth2User loadUser(OAuth2UserRequest userRequest) throws OAuth2AuthenticationException {
    OAuth2User carregado = delegateOAuth2.loadUser(userRequest);
    return enriquecerOAuth2(carregado);
  }

  @Transactional(readOnly = true)
  public OidcUser loadOidcUser(OidcUserRequest userRequest) throws OAuth2AuthenticationException {
    OidcUser carregado = delegateOidc.loadUser(userRequest);
    return enriquecerOidc(carregado);
  }

  public OAuth2User enriquecerOAuth2(OAuth2User usuarioExterno) {
    String email = extrairEmail(usuarioExterno);
    Usuario usuario = buscarUsuarioAtivoOuRecusar(email);
    return new DefaultOAuth2User(
        List.of(new SimpleGrantedAuthority("ROLE_" + usuario.getPerfil().name())),
        usuarioExterno.getAttributes(),
        "email");
  }

  public OidcUser enriquecerOidc(OidcUser usuarioExterno) {
    String email = extrairEmail(usuarioExterno);
    Usuario usuario = buscarUsuarioAtivoOuRecusar(email);
    return new DefaultOidcUser(
        List.of(new SimpleGrantedAuthority("ROLE_" + usuario.getPerfil().name())),
        usuarioExterno.getIdToken(),
        usuarioExterno.getUserInfo(),
        "email");
  }

  private Usuario buscarUsuarioAtivoOuRecusar(String email) {
    if (email == null || email.isBlank()) {
      throw recusado();
    }
    String normalizado = email.trim().toLowerCase(Locale.ROOT);
    return usuarios.findByEmail(normalizado).filter(Usuario::isAtivo).orElseThrow(this::recusado);
  }

  private static String extrairEmail(OAuth2User user) {
    Object attr = user.getAttributes().get("email");
    return attr == null ? null : attr.toString();
  }

  private OAuth2AuthenticationException recusado() {
    return new OAuth2AuthenticationException(
        new OAuth2Error(CODIGO_ACESSO_NAO_LIBERADO),
        "Acesso não liberado. Seu e-mail não está cadastrado ou está inativo.");
  }
}
