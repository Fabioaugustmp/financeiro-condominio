package br.com.condominio.financeiro.espelho;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.web.client.RestClient;

/** Registra os beans do cliente Google do espelho e habilita o agendador da fila (FIN-081/083). */
@Configuration
@EnableScheduling
@EnableConfigurationProperties(EspelhoProperties.class)
public class EspelhoConfig {

  @Bean
  ArmazenamentoTokenGoogle armazenamentoTokenGoogle(EspelhoProperties props) {
    return new ArmazenamentoTokenGoogle(props.tokenFile());
  }

  @Bean
  @ConditionalOnMissingBean(ProvedorTokenGoogle.class)
  ProvedorTokenGoogle provedorTokenGoogle(
      EspelhoProperties props, ArmazenamentoTokenGoogle armazenamento) {
    return new CredencialGoogle(props, armazenamento);
  }

  @Bean
  ClienteSheets clienteSheets(
      ObjectProvider<RestClient.Builder> builders,
      EspelhoProperties props,
      ProvedorTokenGoogle tokens) {
    RestClient.Builder builder = builders.getIfAvailable(RestClient::builder).clone();
    return new ClienteSheets(builder, props, tokens);
  }

  @Bean
  ClienteDrive clienteDrive(
      ObjectProvider<RestClient.Builder> builders,
      EspelhoProperties props,
      ProvedorTokenGoogle tokens) {
    RestClient.Builder builder = builders.getIfAvailable(RestClient::builder).clone();
    return new ClienteDrive(builder, props, tokens);
  }

  @Bean
  AutorizadorOAuthGoogle autorizadorOAuthGoogle(
      EspelhoProperties props,
      ArmazenamentoTokenGoogle armazenamento,
      ObjectProvider<RestClient.Builder> builders) {
    RestClient.Builder builder = builders.getIfAvailable(RestClient::builder).clone();
    return new AutorizadorOAuthGoogle(props, armazenamento, builder);
  }

  @Bean
  DiagnosticoEspelho diagnosticoEspelho(ClienteSheets sheets, EspelhoProperties props) {
    return new DiagnosticoEspelho(sheets, props);
  }

  @Bean
  VerificadorPlanilha verificadorPlanilha(ClienteSheets sheets) {
    return new VerificadorPlanilha(sheets);
  }

  @Bean
  FormatadorEspelho formatadorEspelho() {
    return new FormatadorEspelho();
  }
}
