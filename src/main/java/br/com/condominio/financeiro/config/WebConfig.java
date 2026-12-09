package br.com.condominio.financeiro.config;

import br.com.condominio.financeiro.usuario.UsuarioAtual;
import br.com.condominio.financeiro.usuario.UsuarioEmUsoInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
class WebConfig implements WebMvcConfigurer {

  private final UsuarioAtual usuarioAtual;

  WebConfig(UsuarioAtual usuarioAtual) {
    this.usuarioAtual = usuarioAtual;
  }

  @Override
  public void addInterceptors(InterceptorRegistry registro) {
    registro
        .addInterceptor(new UsuarioEmUsoInterceptor(usuarioAtual))
        .excludePathPatterns(
            "/escolher-usuario",
            "/usuario-em-uso",
            "/transparencia",
            "/transparencia/**",
            "/css/**",
            "/js/**",
            "/img/**",
            "/actuator/**",
            "/error",
            "/favicon.ico");
  }
}
