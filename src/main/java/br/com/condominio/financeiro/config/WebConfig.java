package br.com.condominio.financeiro.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Configuração Web MVC. A partir da fase 7 (FIN-075/076), a proteção de rotas e o redirecionamento
 * para {@code /login} ficam sob responsabilidade do Spring Security ({@code SegurancaConfig}).
 */
@Configuration
class WebConfig implements WebMvcConfigurer {}
