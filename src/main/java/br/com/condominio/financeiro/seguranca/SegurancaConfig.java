package br.com.condominio.financeiro.seguranca;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;

/**
 * Configuração central de segurança (FIN-074 a FIN-079): login por e-mail/senha (BCrypt), login
 * opcional com Google OAuth2 quando configurado, mapa de acesso por rota, {@code @PreAuthorize},
 * CSRF ativo e cabeçalhos de endurecimento HTTP.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SegurancaConfig {

  private static final String CSP =
      "default-src 'self'; "
          + "script-src 'self' 'unsafe-inline' https://cdn.jsdelivr.net; "
          + "style-src 'self' 'unsafe-inline' https://fonts.googleapis.com; "
          + "font-src 'self' https://fonts.gstatic.com; "
          + "img-src 'self' data: blob:; "
          + "form-action 'self'; "
          + "frame-ancestors 'none'";

  @Bean
  PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder();
  }

  @Bean
  SecurityFilterChain securityFilterChain(
      HttpSecurity http,
      GoogleOAuth2UserService googleOAuth2UserService,
      ObjectProvider<ClientRegistrationRepository> oauthClients,
      Environment environment)
      throws Exception {
    boolean localAtivo = environment.acceptsProfiles(Profiles.of("local"));

    http.authorizeHttpRequests(auth -> {
      auth.requestMatchers(
              "/login",
              "/acesso-nao-liberado",
              "/acesso-negado",
              "/transparencia",
              "/transparencia/**",
              "/css/**",
              "/js/**",
              "/img/**",
              "/favicon.ico",
              "/actuator/health",
              "/error")
          .permitAll();

      if (localAtivo) {
        auth.requestMatchers("/escolher-usuario", "/usuario-em-uso", "/dev/**").permitAll();
      }

      // Mapa de acesso por rota (ESPECIFICACAO, seção 4 + perfil ADMIN)
      auth.requestMatchers(
              "/despesas/nova",
              "/despesas/nova/**",
              "/despesas/*/editar",
              "/despesas/*/comprovante-pagamento",
              "/a-pagar",
              "/a-pagar/**",
              "/entradas/nova",
              "/transferencias/nova")
          .hasRole("LANCADOR");
      auth.requestMatchers("/despesas/*/cancelar").hasAnyRole("LANCADOR", "FINANCEIRO");
      auth.requestMatchers(
              "/a-aprovar", "/a-aprovar/**", "/despesas/*/aprovar", "/despesas/*/recusar")
          .hasAnyRole("FINANCEIRO", "SINDICO");
      auth.requestMatchers("/extrato", "/extrato/**", "/conciliacao", "/conciliacao/**")
          .hasRole("FINANCEIRO");
      auth.requestMatchers("/fechamento/fechar").hasRole("FINANCEIRO");
      auth.requestMatchers("/fechamento/assinar").hasRole("REVISOR");
      auth.requestMatchers("/fechamento", "/fechamento/**").hasAnyRole("FINANCEIRO", "REVISOR");
      auth.requestMatchers("/relatorios", "/relatorios/**", "/despesas/exportar.csv")
          .hasAnyRole("FINANCEIRO", "SINDICO", "REVISOR", "ADMIN");
      auth.requestMatchers(
              "/cadastros/usuarios",
              "/cadastros/usuarios/**",
              "/espelho",
              "/espelho/**",
              "/admin/carga",
              "/admin/carga/**")
          .hasAnyRole("FINANCEIRO", "ADMIN");
      auth.requestMatchers("/comprovantes/**").authenticated();
      auth.anyRequest().authenticated();
    });

    http.formLogin(form ->
        form.loginPage("/login")
            .usernameParameter("email")
            .passwordParameter("senha")
            .defaultSuccessUrl("/", false)
            .failureUrl("/login?erro")
            .permitAll());

    if (oauthClients.getIfAvailable() != null) {
      http.oauth2Login(oauth ->
          oauth
              .loginPage("/login")
              .userInfoEndpoint(userInfo ->
                  userInfo
                      .userService(googleOAuth2UserService)
                      .oidcUserService(googleOAuth2UserService::loadOidcUser))
              .defaultSuccessUrl("/", false)
              .failureUrl("/acesso-nao-liberado"));
    }

    http.logout(logout ->
        logout
            .logoutUrl("/logout")
            .logoutSuccessUrl("/login?saiu")
            .invalidateHttpSession(true)
            .deleteCookies("JSESSIONID")
            .permitAll());

    http.exceptionHandling(ex ->
        ex.accessDeniedHandler((request, response, accessDeniedException) -> {
          response.setStatus(HttpServletResponse.SC_FORBIDDEN);
          request.getRequestDispatcher("/acesso-negado").forward(request, response);
        }));

    http.headers(headers ->
        headers
            .frameOptions(frame -> frame.deny())
            .contentSecurityPolicy(csp -> csp.policyDirectives(CSP))
            .referrerPolicy(ref ->
                ref.policy(
                    ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
            .permissionsPolicyHeader(
                perm -> perm.policy("camera=(self), microphone=(), geolocation=()")));

    return http.build();
  }
}
