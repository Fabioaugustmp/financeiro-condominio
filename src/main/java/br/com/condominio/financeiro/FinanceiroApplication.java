package br.com.condominio.financeiro;

import br.com.condominio.financeiro.config.RelogioConfig;
import java.util.Locale;
import java.util.TimeZone;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class FinanceiroApplication {

  public static void main(String[] args) {
    // Português do Brasil e fuso de São Paulo para toda a JVM (datas, números, Hibernate).
    Locale.setDefault(Locale.forLanguageTag("pt-BR"));
    TimeZone.setDefault(TimeZone.getTimeZone(RelogioConfig.FUSO));
    SpringApplication.run(FinanceiroApplication.class, args);
  }
}
