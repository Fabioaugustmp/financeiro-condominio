package br.com.condominio.financeiro.usuario;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** Troca a implementação provisória pela fixa, nos testes que importam esta configuração. */
@TestConfiguration(proxyBeanMethods = false)
public class UsuarioAtualFixoConfig {

  @Bean
  @Primary
  UsuarioAtualFixo usuarioAtualFixo() {
    return new UsuarioAtualFixo();
  }
}
