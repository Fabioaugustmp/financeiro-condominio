package br.com.condominio.financeiro.alerta;

import br.com.condominio.financeiro.despesa.Comprovante;
import br.com.condominio.financeiro.despesa.ComprovanteRepository;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.StatusDespesa;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Regra A10: mesmo arquivo ({@code sha256}) anexado em duas despesas diferentes (ESPECIFICACAO).
 */
@Component
@Order(10)
public class RegraA10ArquivoDuplicadoSha256 implements RegraAlerta {

  private final ComprovanteRepository comprovantes;

  public RegraA10ArquivoDuplicadoSha256(ComprovanteRepository comprovantes) {
    this.comprovantes = comprovantes;
  }

  @Override
  public String codigo() {
    return "A10";
  }

  @Override
  public List<AlertaDetectado> avaliar(Despesa despesa) {
    if (despesa.getId() == null) {
      return List.of();
    }
    List<AlertaDetectado> alertas = new ArrayList<>();
    Set<String> hashesVistos = new HashSet<>();
    for (Comprovante comp : comprovantes.findByDespesaIdOrderByIdAsc(despesa.getId())) {
      String sha = comp.getSha256();
      if (sha == null || sha.isBlank() || !hashesVistos.add(sha)) {
        continue;
      }
      if (comprovantes.existsBySha256AndDespesaIdNotAndDespesaStatusNot(
          sha, despesa.getId(), StatusDespesa.CANCELADA)) {
        String nome = comp.getArquivoNome() == null ? "comprovante" : comp.getArquivoNome();
        alertas.add(
            new AlertaDetectado(
                codigo(),
                "O arquivo \""
                    + nome
                    + "\" já foi anexado em outra despesa. Confira se o comprovante foi reutilizado por engano."));
      }
    }
    return alertas;
  }
}
