package br.com.condominio.financeiro.seguranca;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;

/**
 * Ativa automaticamente o login opcional com Google OAuth2 somente quando {@code GOOGLE_CLIENT_ID}
 * e {@code GOOGLE_CLIENT_SECRET} estiverem preenchidos no ambiente (FIN-074). Sem essas variáveis,
 * o sistema opera normalmente apenas com login por e-mail e senha.
 */
@Configuration
@ConditionalOnExpression(
    "!'${GOOGLE_CLIENT_ID:}'.isBlank() && !'${GOOGLE_CLIENT_SECRET:}'.isBlank()")
class GoogleOAuth2ClientConfig {

  @Bean
  ClientRegistrationRepository googleClientRegistrationRepository(
      @Value("${GOOGLE_CLIENT_ID}") String clientId,
      @Value("${GOOGLE_CLIENT_SECRET}") String clientSecret) {
    ClientRegistration google =
        CommonOAuth2Provider.GOOGLE
            .getBuilder("google")
            .clientId(clientId.trim())
            .clientSecret(clientSecret.trim())
            .scope("openid", "profile", "email")
            .build();
    return new InMemoryClientRegistrationRepository(google);
  }
}
