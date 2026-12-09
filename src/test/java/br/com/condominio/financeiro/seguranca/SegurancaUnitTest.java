package br.com.condominio.financeiro.seguranca;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.condominio.financeiro.armazenamento.AssinadorUrlArquivo;
import br.com.condominio.financeiro.armazenamento.LocalArmazenamento;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;

/**
 * Testes unitários da Fase 7: login por senha, Google OAuth2 restrito, bootstrap ADMIN e URL
 * assinada.
 */
@ExtendWith(MockitoExtension.class)
class SegurancaUnitTest {

  @Mock UsuarioRepository usuarios;

  private final PasswordEncoder encoder = new BCryptPasswordEncoder();

  @Test
  void userDetailsServiceCarregaAtivoComSenhaERecusaInativoSemSenhaOuInexistente() {
    UsuarioDetailsService service = new UsuarioDetailsService(usuarios);

    Usuario ativo = Usuario.novo("admin@cond.com", "Admin", Perfil.ADMIN);
    ativo.definirSenhaHash(encoder.encode("Segredo@123"));
    when(usuarios.findByEmail("admin@cond.com")).thenReturn(Optional.of(ativo));

    UserDetails loaded = service.loadUserByUsername("  ADMIN@cond.com ");
    assertThat(loaded.getUsername()).isEqualTo("admin@cond.com");
    assertThat(loaded.getAuthorities()).extracting("authority").containsExactly("ROLE_ADMIN");
    assertThat(encoder.matches("Segredo@123", loaded.getPassword())).isTrue();

    Usuario semSenha = Usuario.novo("google@cond.com", "Google", Perfil.SINDICO);
    when(usuarios.findByEmail("google@cond.com")).thenReturn(Optional.of(semSenha));
    assertThatThrownBy(() -> service.loadUserByUsername("google@cond.com"))
        .isInstanceOf(UsernameNotFoundException.class);

    Usuario inativo = Usuario.novo("inativo@cond.com", "Inativo", Perfil.REVISOR);
    inativo.definirSenhaHash(encoder.encode("Segredo@123"));
    inativo.desativar();
    when(usuarios.findByEmail("inativo@cond.com")).thenReturn(Optional.of(inativo));
    assertThatThrownBy(() -> service.loadUserByUsername("inativo@cond.com"))
        .isInstanceOf(UsernameNotFoundException.class);

    when(usuarios.findByEmail("naoexiste@cond.com")).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.loadUserByUsername("naoexiste@cond.com"))
        .isInstanceOf(UsernameNotFoundException.class);
  }

  @Test
  void googleOAuth2AceitaAtivoERecusaInativoOuInexistente() {
    GoogleOAuth2UserService service = new GoogleOAuth2UserService(usuarios);

    Usuario fin = Usuario.novo("fin@cond.com", "Financeiro", Perfil.FINANCEIRO);
    when(usuarios.findByEmail("fin@cond.com")).thenReturn(Optional.of(fin));

    OAuth2User externoAtivo =
        new DefaultOAuth2User(List.of(), Map.of("email", "FIN@cond.com", "name", "Fin"), "email");
    OAuth2User autenticado = service.enriquecerOAuth2(externoAtivo);
    assertThat(autenticado.getAuthorities())
        .extracting("authority")
        .containsExactly("ROLE_FINANCEIRO");

    Usuario inativo = Usuario.novo("inativo@cond.com", "Inativo", Perfil.SINDICO);
    inativo.desativar();
    when(usuarios.findByEmail("inativo@cond.com")).thenReturn(Optional.of(inativo));
    OAuth2User externoInativo =
        new DefaultOAuth2User(List.of(), Map.of("email", "inativo@cond.com"), "email");
    assertThatThrownBy(() -> service.enriquecerOAuth2(externoInativo))
        .isInstanceOf(OAuth2AuthenticationException.class);

    when(usuarios.findByEmail("estranho@gmail.com")).thenReturn(Optional.empty());
    OAuth2User externoInexistente =
        new DefaultOAuth2User(List.of(), Map.of("email", "estranho@gmail.com"), "email");
    assertThatThrownBy(() -> service.enriquecerOAuth2(externoInexistente))
        .isInstanceOf(OAuth2AuthenticationException.class);

    // E-mail ausente também é recusado
    OAuth2User semEmail = new DefaultOAuth2User(List.of(), Map.of("sub", "123"), "sub");
    assertThatThrownBy(() -> service.enriquecerOAuth2(semEmail))
        .isInstanceOf(OAuth2AuthenticationException.class);

    // Fluxos delegados loadUser e loadOidcUser
    DefaultOAuth2UserService delOAuth2 = mock(DefaultOAuth2UserService.class);
    OidcUserService delOidc = mock(OidcUserService.class);
    GoogleOAuth2UserService comDelegados =
        new GoogleOAuth2UserService(usuarios, delOAuth2, delOidc);

    OAuth2UserRequest reqOAuth2 = mock(OAuth2UserRequest.class);
    when(delOAuth2.loadUser(reqOAuth2)).thenReturn(externoAtivo);
    assertThat(comDelegados.loadUser(reqOAuth2).getAuthorities())
        .extracting("authority")
        .containsExactly("ROLE_FINANCEIRO");

    OidcUserRequest reqOidc = mock(OidcUserRequest.class);
    OidcIdToken idToken =
        OidcIdToken.withTokenValue("tok")
            .claim("sub", "1")
            .claim("email", "fin@cond.com")
            .issuedAt(Instant.now())
            .expiresAt(Instant.now().plusSeconds(60))
            .build();
    OidcUser oidcExterno = new DefaultOidcUser(List.of(), idToken, "email");
    when(delOidc.loadUser(reqOidc)).thenReturn(oidcExterno);
    assertThat(comDelegados.loadOidcUser(reqOidc).getAuthorities())
        .extracting("authority")
        .containsExactly("ROLE_FINANCEIRO");
  }

  @Test
  void bootstrapAdminCriaAdminComSenhaBcryptEIgnoraSeJaExiste() {
    when(usuarios.existsByEmail("admin@cond.com")).thenReturn(false);
    BootstrapAdminRunner runner =
        new BootstrapAdminRunner(
            usuarios, encoder, "ADMIN@cond.com", "SenhaForte123", "Síndico Admin");
    runner.run(null);

    ArgumentCaptor<Usuario> captor = ArgumentCaptor.forClass(Usuario.class);
    verify(usuarios).save(captor.capture());
    Usuario salvo = captor.getValue();
    assertThat(salvo.getEmail()).isEqualTo("admin@cond.com");
    assertThat(salvo.getPerfil()).isEqualTo(Perfil.ADMIN);
    assertThat(salvo.isAtivo()).isTrue();
    assertThat(encoder.matches("SenhaForte123", salvo.getSenhaHash())).isTrue();

    // Se e-mail em branco, não faz nada
    BootstrapAdminRunner vazio = new BootstrapAdminRunner(usuarios, encoder, "", "x", "Admin");
    vazio.run(null);
    verify(usuarios, never()).existsByEmail("");
  }

  @Test
  void assinadorEUrlAssinadaValidamExpiracaoEAdulteracao(@TempDir Path tempDir) {
    Instant agora = Instant.parse("2026-11-16T12:00:00Z");
    Clock clock = Clock.fixed(agora, ZoneOffset.UTC);
    AssinadorUrlArquivo assinador =
        new AssinadorUrlArquivo("chave-secreta-hmac-teste".getBytes(StandardCharsets.UTF_8));
    LocalArmazenamento armazenamento = new LocalArmazenamento(tempDir, assinador, clock);

    String chave = "0123456789abcdef".repeat(4) + ".pdf";
    String url = armazenamento.urlAssinada(chave, Duration.ofMinutes(15));

    assertThat(url).startsWith("/transparencia/comprovantes/arquivo?chave=" + chave + "&exp=");
    long exp = agora.plus(Duration.ofMinutes(15)).getEpochSecond();
    String sig = assinador.assinar(chave, exp);

    assertThat(assinador.validar(chave, exp, sig, agora))
        .isEqualTo(AssinadorUrlArquivo.ResultadoValidacao.VALIDA);
    assertThat(assinador.validar(chave, exp, sig, agora.plus(Duration.ofMinutes(16))))
        .isEqualTo(AssinadorUrlArquivo.ResultadoValidacao.EXPIRADA);
    assertThat(assinador.validar(chave, exp + 1, sig, agora))
        .isEqualTo(AssinadorUrlArquivo.ResultadoValidacao.ADULTERADA);
    assertThat(assinador.validar(chave, exp, sig + "X", agora))
        .isEqualTo(AssinadorUrlArquivo.ResultadoValidacao.ADULTERADA);
  }
}
