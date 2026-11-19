package br.com.condominio.financeiro.config;

import nz.net.ultraq.thymeleaf.layoutdialect.LayoutDialect;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Thymeleaf Layout Dialect: permite que as telas herdem de layout.html. */
@Configuration
public class ThymeleafConfig {

  @Bean
  LayoutDialect layoutDialect() {
    return new LayoutDialect();
  }
}
