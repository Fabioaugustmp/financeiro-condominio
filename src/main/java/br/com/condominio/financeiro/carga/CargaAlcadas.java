package br.com.condominio.financeiro.carga;

import br.com.condominio.financeiro.cadastro.alcada.Alcada;
import br.com.condominio.financeiro.cadastro.alcada.AlcadaRepository;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Importa {@code dados/alcadas.csv} como a alçada inicial vigente. Idempotente: se já existir
 * alçada cadastrada, ignora sem duplicar.
 */
@Component
@Order(4)
class CargaAlcadas implements ImportadorCarga {

  /** Início do período histórico migrado de {@code dados/} (01/11/2025). */
  static final LocalDate VIGENCIA_INICIAL = LocalDate.of(2025, 11, 1);

  private final AlcadaRepository alcadas;
  private final Path arquivo;

  CargaAlcadas(AlcadaRepository alcadas, @Value("${carga.pasta:dados}") String pasta) {
    this.alcadas = alcadas;
    this.arquivo = Path.of(pasta, "alcadas.csv");
  }

  @Override
  public String nome() {
    return "alcadas";
  }

  @Override
  @Transactional
  public ResumoImportacao importar() {
    BigDecimal limiteUmaAprovacao = null;
    BigDecimal limiteAssembleia = null;
    List<String> erros = new ArrayList<>();
    for (LeitorCsv.Linha linha : LeitorCsv.ler(arquivo)) {
      String regra = linha.get("Regra").toLowerCase(Locale.ROOT);
      String valorTexto = linha.get("Valor (R$)");
      BigDecimal valor;
      try {
        valor = new BigDecimal(valorTexto.replace(",", "."));
      } catch (NumberFormatException e) {
        erros.add("Linha " + linha.numero() + ": valor inválido \"" + valorTexto + "\".");
        continue;
      }
      if (regra.contains("1 aprovação")) {
        limiteUmaAprovacao = valor;
      } else if (regra.contains("assembleia")) {
        limiteAssembleia = valor;
      }
    }
    if (limiteUmaAprovacao == null || limiteAssembleia == null) {
      erros.add("Não foi possível ler os dois limites de aprovação em alcadas.csv.");
      return new ResumoImportacao(0, 0, erros);
    }
    if (limiteUmaAprovacao.signum() < 0 || limiteAssembleia.compareTo(limiteUmaAprovacao) < 0) {
      erros.add("O limite da assembleia deve ser igual ou maior que o de uma aprovação.");
      return new ResumoImportacao(0, 0, erros);
    }
    if (alcadas.findFirstByOrderByVigenteDesdeDesc().isPresent()) {
      return new ResumoImportacao(0, 1, erros);
    }
    alcadas.save(Alcada.nova(limiteUmaAprovacao, limiteAssembleia, VIGENCIA_INICIAL, null, null));
    return new ResumoImportacao(1, 0, erros);
  }
}
