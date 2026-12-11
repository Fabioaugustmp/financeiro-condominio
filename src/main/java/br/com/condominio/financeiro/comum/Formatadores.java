package br.com.condominio.financeiro.comum;

import static br.com.condominio.financeiro.config.RelogioConfig.FUSO;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * Formatação de valores para as telas, em pt-BR. Exposta aos templates como bean {@code fmt}:
 * {@code ${@fmt.dinheiro(valor)}}.
 *
 * <p>Dinheiro: {@code R$ 73.211,08}; negativo: {@code -R$ 1.250,00}. Datas: {@code dd/MM/yyyy};
 * competência: {@code MM/yyyy}; data e hora: {@code dd/MM/yyyy HH:mm}, no fuso de São Paulo.
 */
@Component("fmt")
public class Formatadores {

  static final Locale PT_BR = Locale.forLanguageTag("pt-BR");

  private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
  private static final DateTimeFormatter COMPETENCIA = DateTimeFormatter.ofPattern("MM/yyyy");
  private static final DateTimeFormatter DATA_HORA =
      DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

  /**
   * {@code 73211.08} vira {@code R$ 73.211,08}. Arredonda com HALF_EVEN, como o resto do sistema.
   */
  public String dinheiro(BigDecimal valor) {
    if (valor == null) {
      return "";
    }
    BigDecimal v = valor.setScale(2, RoundingMode.HALF_EVEN);
    String sinal = v.signum() < 0 ? "-" : "";
    return sinal + "R$ " + numero(v.abs());
  }

  /** {@code 2026-10-16} vira {@code 16/10/2026}. */
  public String data(LocalDate data) {
    return data == null ? "" : DATA.format(data);
  }

  /** {@code 2026-10-01} vira {@code 10/2026}. A competência é sempre o dia 1. */
  public String competencia(LocalDate competencia) {
    return competencia == null ? "" : COMPETENCIA.format(competencia);
  }

  /** Converte para o fuso de São Paulo antes de formatar: {@code 16/10/2026 14:32}. */
  public String dataHora(OffsetDateTime momento) {
    return momento == null ? "" : DATA_HORA.format(momento.atZoneSameInstant(FUSO));
  }

  /** Só a data, no fuso de São Paulo: {@code 16/10/2026} (FIN-098). */
  public String dataDoMomento(OffsetDateTime momento) {
    return momento == null ? "" : DATA.format(momento.atZoneSameInstant(FUSO));
  }

  /** Nome do mês em português, com inicial maiúscula: 1 vira "Janeiro". */
  public String nomeMes(int mes) {
    return java.time.Month.of(mes)
        .getDisplayName(java.time.format.TextStyle.FULL, PT_BR)
        .transform(nome -> Character.toUpperCase(nome.charAt(0)) + nome.substring(1));
  }

  /** Nome do mês em português com ano: {@code 2026-10} vira {@code Outubro/2026}. */
  public String mesAno(java.time.YearMonth mes) {
    return mes == null ? "" : nomeMes(mes.getMonthValue()) + "/" + mes.getYear();
  }

  /** Percentual com uma casa decimal em pt-BR: {@code 4.4} vira {@code 4,4%}. */
  public String percentual(BigDecimal valor) {
    if (valor == null) {
      return "";
    }
    BigDecimal v = valor.setScale(1, RoundingMode.HALF_EVEN);
    DecimalFormatSymbols simbolos = DecimalFormatSymbols.getInstance(PT_BR);
    DecimalFormat formato = new DecimalFormat("#,##0.0", simbolos);
    return formato.format(v) + "%";
  }

  /** Número com duas casas e vírgula decimal, sem R$: 1234.5 vira "1.234,50". */
  public String numeroDecimal(BigDecimal valor) {
    return valor == null ? "" : numero(valor.setScale(2, RoundingMode.HALF_EVEN));
  }

  /** CPF ou CNPJ formatado para a tela. Vazio se não houver. */
  public String documento(String documento) {
    return Documentos.formatar(documento);
  }

  /** CPF mascarado para listas ({@code ***.456.789-**}). */
  public String cpfMascarado(String documento) {
    return Documentos.mascararCpf(documento);
  }

  private static String numero(BigDecimal valorAbsoluto) {
    DecimalFormatSymbols simbolos = DecimalFormatSymbols.getInstance(PT_BR);
    // DecimalFormat não é thread-safe: um por chamada.
    DecimalFormat formato = new DecimalFormat("#,##0.00", simbolos);
    return formato.format(valorAbsoluto);
  }
}
