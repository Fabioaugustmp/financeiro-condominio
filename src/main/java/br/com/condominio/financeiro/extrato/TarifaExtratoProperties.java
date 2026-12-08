package br.com.condominio.financeiro.extrato;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Termos configuráveis que identificam tarifas bancárias no memo do extrato OFX (FIN-054). */
@Component
@ConfigurationProperties(prefix = "conciliacao.tarifa")
public class TarifaExtratoProperties {

  private List<String> termos =
      new ArrayList<>(
          List.of(
              "TARIFA", "TAR ", "MANUTENCAO CONTA", "PACOTE SERVICOS", "CESTA SERVICOS", "IOF"));

  public List<String> getTermos() {
    return termos;
  }

  public void setTermos(List<String> termos) {
    this.termos = termos == null ? new ArrayList<>() : new ArrayList<>(termos);
  }

  public boolean corresponde(String memo) {
    if (memo == null || memo.isBlank() || termos == null || termos.isEmpty()) {
      return false;
    }
    String memoNorm = normalizar(memo);
    for (String termo : termos) {
      if (termo == null || termo.isBlank()) {
        continue;
      }
      if (memoNorm.contains(normalizar(termo))) {
        return true;
      }
    }
    return false;
  }

  private static String normalizar(String texto) {
    String semAcento = Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
    return semAcento.toUpperCase(Locale.ROOT);
  }
}
