package br.com.condominio.financeiro.config;

import br.com.condominio.financeiro.comum.ValorMonetarioFormatterFactory;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Configuration;
import org.springframework.format.FormatterRegistry;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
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

  /**
   * A mesma URL de lista devolve a página inteira ou só o fragmento, conforme o cabeçalho {@code
   * HX-Request} (FIN-100). {@code Vary} impede o navegador de reaproveitar uma resposta pela outra.
   */
  @Override
  public void addInterceptors(InterceptorRegistry registro) {
    registro.addInterceptor(
        new HandlerInterceptor() {
          @Override
          public boolean preHandle(
              HttpServletRequest requisicao, HttpServletResponse resposta, Object handler) {
            resposta.addHeader("Vary", "HX-Request");
            return true;
          }
        });
  }
}
