package br.com.condominio.financeiro.alerta;

import br.com.condominio.financeiro.despesa.Despesa;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Regra A05: competência citada na descrição diferente do campo competência, ou incompatível com a
 * data de pagamento (ex.: erro de ano como "02-2025" pago em mar/2026, ACHADOS.md).
 */
@Component
@Order(5)
public class RegraA05CompetenciaDivergenteNoTexto implements RegraAlerta {

  private static final DateTimeFormatter COMPETENCIA_BR = DateTimeFormatter.ofPattern("MM/yyyy");
  private static final DateTimeFormatter DATA_BR = DateTimeFormatter.ofPattern("dd/MM/yyyy");
  private static final long MAX_MESES_ATE_PAGAMENTO = 3;

  // Casa MM/YYYY ou MM-YYYY sem confundir com datas completas DD/MM/YYYY.
  private static final Pattern NUMERICA =
      Pattern.compile("(?<![\\d/\\-])(0?[1-9]|1[0-2])\\s*[/\\-]\\s*(20\\d{2})(?!\\d)");

  // Casa nome ou abreviação de mês em português + separador + ano (ex.: JANEIRO/2025, JAN/2026).
  private static final Pattern POR_EXTENSO =
      Pattern.compile(
          "\\b(janeiro|jan|fevereiro|fev|marco|mar|abril|abr|maio|mai|junho|jun|julho|jul|agosto|ago|setembro|set|outubro|out|novembro|nov|dezembro|dez)"
              + "\\s*(?:[/\\-]|\\s+de\\s+|\\s+)(20\\d{2})(?!\\d)");

  private static final Map<String, Integer> MESES =
      Map.ofEntries(
          Map.entry("janeiro", 1),
          Map.entry("jan", 1),
          Map.entry("fevereiro", 2),
          Map.entry("fev", 2),
          Map.entry("marco", 3),
          Map.entry("mar", 3),
          Map.entry("abril", 4),
          Map.entry("abr", 4),
          Map.entry("maio", 5),
          Map.entry("mai", 5),
          Map.entry("junho", 6),
          Map.entry("jun", 6),
          Map.entry("julho", 7),
          Map.entry("jul", 7),
          Map.entry("agosto", 8),
          Map.entry("ago", 8),
          Map.entry("setembro", 9),
          Map.entry("set", 9),
          Map.entry("outubro", 10),
          Map.entry("out", 10),
          Map.entry("novembro", 11),
          Map.entry("nov", 11),
          Map.entry("dezembro", 12),
          Map.entry("dez", 12));

  @Override
  public String codigo() {
    return "A05";
  }

  @Override
  public List<AlertaDetectado> avaliar(Despesa despesa) {
    if (despesa.getDescricao() == null
        || despesa.getDescricao().isBlank()
        || despesa.getCompetencia() == null) {
      return List.of();
    }
    Set<LocalDate> citadas = extrairCompetencias(despesa.getDescricao());
    if (citadas.isEmpty()) {
      return List.of();
    }
    LocalDate competencia = despesa.getCompetencia().withDayOfMonth(1);
    List<AlertaDetectado> alertas = new ArrayList<>();
    for (LocalDate citada : citadas) {
      if (!citada.equals(competencia)) {
        alertas.add(
            new AlertaDetectado(
                codigo(),
                "A descrição cita a competência "
                    + COMPETENCIA_BR.format(citada)
                    + ", diferente do campo competência ("
                    + COMPETENCIA_BR.format(competencia)
                    + "). Confira qual mês está correto."));
      } else if (despesa.getDataPagamento() != null) {
        long meses =
            Math.abs(
                ChronoUnit.MONTHS.between(citada, despesa.getDataPagamento().withDayOfMonth(1)));
        if (meses > MAX_MESES_ATE_PAGAMENTO) {
          alertas.add(
              new AlertaDetectado(
                  codigo(),
                  "A competência citada na descrição ("
                      + COMPETENCIA_BR.format(citada)
                      + ") é incompatível com a data de pagamento ("
                      + DATA_BR.format(despesa.getDataPagamento())
                      + "). Confira se o ano foi digitado corretamente."));
        }
      }
    }
    return alertas;
  }

  static Set<LocalDate> extrairCompetencias(String descricao) {
    String normalizada =
        Normalizer.normalize(descricao, Normalizer.Form.NFD)
            .replaceAll("\\p{M}", "")
            .toLowerCase(Locale.ROOT);
    Set<LocalDate> encontradas = new LinkedHashSet<>();

    Matcher mNum = NUMERICA.matcher(normalizada);
    while (mNum.find()) {
      int mes = Integer.parseInt(mNum.group(1));
      int ano = Integer.parseInt(mNum.group(2));
      encontradas.add(LocalDate.of(ano, mes, 1));
    }

    Matcher mExt = POR_EXTENSO.matcher(normalizada);
    while (mExt.find()) {
      int mes = MESES.get(mExt.group(1));
      int ano = Integer.parseInt(mExt.group(2));
      encontradas.add(LocalDate.of(ano, mes, 1));
    }
    return encontradas;
  }
}
