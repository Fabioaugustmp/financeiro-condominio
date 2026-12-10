package br.com.condominio.financeiro.comum;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Set;
import org.springframework.format.AnnotationFormatterFactory;
import org.springframework.format.Formatter;
import org.springframework.format.Parser;
import org.springframework.format.Printer;

/** Liga {@link ValorMonetario} a {@link ValoresMonetarios} no binding do Spring MVC (FIN-095). */
public class ValorMonetarioFormatterFactory implements AnnotationFormatterFactory<ValorMonetario> {

  private static final Formatter<BigDecimal> FORMATADOR =
      new Formatter<>() {
        @Override
        public BigDecimal parse(String texto, Locale locale) {
          return ValoresMonetarios.ler(texto);
        }

        @Override
        public String print(BigDecimal valor, Locale locale) {
          return ValoresMonetarios.escrever(valor);
        }
      };

  @Override
  public Set<Class<?>> getFieldTypes() {
    return Set.of(BigDecimal.class);
  }

  @Override
  public Printer<?> getPrinter(ValorMonetario anotacao, Class<?> tipo) {
    return FORMATADOR;
  }

  @Override
  public Parser<?> getParser(ValorMonetario anotacao, Class<?> tipo) {
    return FORMATADOR;
  }
}
