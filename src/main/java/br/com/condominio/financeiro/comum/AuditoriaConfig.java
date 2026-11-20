package br.com.condominio.financeiro.comum;

import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtual;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.auditing.DateTimeProvider;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/** Auditoria do Spring Data: autor pelo usuário em uso, datas pelo relógio do sistema. */
@Configuration
@EnableJpaAuditing(dateTimeProviderRef = "dataHoraAuditoria")
class AuditoriaConfig {

  @Bean
  DateTimeProvider dataHoraAuditoria(Clock clock) {
    return () -> Optional.of(OffsetDateTime.now(clock));
  }

  @Bean
  AuditorAware<String> auditorAware(UsuarioAtual usuarioAtual) {
    return () -> usuarioAtual.atual().map(Usuario::getEmail);
  }
}
