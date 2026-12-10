package br.com.condominio.financeiro.config;

import br.com.condominio.financeiro.comum.ValorMonetarioFormatterFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.format.FormatterRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Configuração Web MVC. A partir da fase 7 (FIN-075/076), a proteção de rotas e o redirecionamento
 * para {@code /login} ficam sob responsabilidade do Spring Security ({@code SegurancaConfig}).
 */
@Configuration
class WebConfig implements WebMvcConfigurer {

  /** Campos com {@code @ValorMonetario} aceitam "1.234,56" e mostram o valor assim (FIN-095). */
  @Override
  public void addFormatters(FormatterRegistry registro) {
    registro.addFormatterForFieldAnnotation(new ValorMonetarioFormatterFactory());
  }
}
