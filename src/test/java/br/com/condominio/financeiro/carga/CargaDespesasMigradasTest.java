package br.com.condominio.financeiro.carga;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.alerta.Alerta;
import br.com.condominio.financeiro.alerta.AlertaRepository;
import br.com.condominio.financeiro.despesa.ComprovanteRepository;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaRepository;
import br.com.condominio.financeiro.despesa.StatusDespesa;
import br.com.condominio.financeiro.entrada.TransferenciaInterna;
import br.com.condominio.financeiro.entrada.TransferenciaInternaRepository;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * Testes da FIN-038: importação real de {@code dados/despesas_migradas.csv} conferindo 553 linhas
 * (535 despesas + 18 transferências), soma exata de valor líquido (R$ 2.278.731,57), idempotência,
 * comprovantes externos, data inválida preservada e disparo dos alertas de {@code ACHADOS.md}.
 */
class CargaDespesasMigradasTest extends IntegracaoTest {

  @Autowired List<ImportadorCarga> importadores;
  @Autowired DespesaRepository despesas;
  @Autowired TransferenciaInternaRepository transferencias;
  @Autowired ComprovanteRepository comprovantes;
  @Autowired AlertaRepository alertas;
  @Autowired JdbcTemplate jdbc;

  @Test
  @Transactional
  void importa553LinhasComSomaExataAlertasEIdempotencia() {
    assumeTrue(
        Files.exists(Path.of("dados", "despesas_migradas.csv")),
        "dados/despesas_migradas.csv não está no disco.");

    jdbc.execute("DELETE FROM alerta");
    jdbc.execute("DELETE FROM comprovante");
    jdbc.execute("DELETE FROM despesa");
    jdbc.execute("DELETE FROM transferencia_interna");
    jdbc.execute("DELETE FROM contrato");
    jdbc.execute("DELETE FROM orcamento");
    jdbc.execute("DELETE FROM fornecedor");
    jdbc.execute("DELETE FROM categoria");
    jdbc.execute("DELETE FROM alcada");
    jdbc.execute("DELETE FROM conta");

    for (ImportadorCarga imp : importadores) {
      imp.importar();
    }

    // Após FIN-048: 535 despesas + 18 transferências internas (R$ 4.399,50) = 553 linhas (R$
    // 2.278.731,57).
    List<Despesa> todas = despesas.findAll();
    assertThat(todas).hasSize(535);
    assertThat(todas).allMatch(d -> d.getStatus() == StatusDespesa.MIGRADA);
    assertThat(todas).noneMatch(Despesa::isTransferenciaMigrada);

    List<TransferenciaInterna> listaTransf = transferencias.findTodasDetalhadas();
    assertThat(listaTransf).hasSize(18);
    assertThat(listaTransf)
        .allSatisfy(t -> {
          assertThat(t.getContaOrigem().getNome()).isEqualTo("Sicoob conta corrente");
          assertThat(t.getContaDestino().getNome()).isEqualTo("Conta Mercado Pago do condomínio");
        });

    BigDecimal somaTransf =
        listaTransf.stream()
            .map(TransferenciaInterna::getValor)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    assertThat(somaTransf).isEqualByComparingTo("4399.50");

    BigDecimal somaDespesas =
        todas.stream().map(Despesa::getValorLiquido).reduce(BigDecimal.ZERO, BigDecimal::add);
    assertThat(somaDespesas.add(somaTransf)).isEqualByComparingTo("2278731.57");

    // Reexecutar todos os importadores é 100% idempotente.
    for (ImportadorCarga imp : importadores) {
      ResumoImportacao r = imp.importar();
      assertThat(r.criados()).as("idempotência de %s", imp.nome()).isZero();
      assertThat(r.erros()).as("erros de %s", imp.nome()).isEmpty();
    }
    assertThat(despesas.count()).isEqualTo(535);
    assertThat(transferencias.count()).isEqualTo(18);

    // Comprovantes externos separados por vírgula (D0002 tem 4 links do Drive).
    Despesa d0002 = despesas.findByCodigo("D0002").orElseThrow();
    assertThat(comprovantes.findByDespesaIdOrderByIdAsc(d0002.getId()))
        .hasSize(4)
        .allMatch(c ->
            c.getUrlExterna() != null && c.getUrlExterna().startsWith("https://drive.google.com/"));

    // Data inválida preservada em D0163 com alerta DATA_INVALIDA.
    Despesa d0163 = despesas.findByCodigo("D0163").orElseThrow();
    assertThat(d0163.getDataPagamento()).isNull();
    assertThat(d0163.getDataPagamentoOriginal()).isEqualTo("04/02/0226");
    assertThat(regrasDa("D0163")).contains("DATA_INVALIDA");

    // Alertas de ACHADOS.md disparados automaticamente pela carga.
    assertThat(regrasDa("D0158")).contains("A01");
    assertThat(regrasDa("D0177")).contains("A01");
    assertThat(regrasDa("D0187")).contains("A01");
    assertThat(regrasDa("D0220")).contains("A01");
    assertThat(regrasDa("D0090")).contains("A02");
    assertThat(regrasDa("D0365")).contains("A02");
    assertThat(regrasDa("D0175")).contains("A04"); // Guardia jan/2026
    assertThat(regrasDa("D0109")).contains("A04"); // Otis dez/2025
    assertThat(regrasDa("D0287")).contains("A04"); // Advogado mar/2026
    assertThat(regrasDa("D0151")).contains("A05");
    assertThat(regrasDa("D0225")).contains("A05");
    assertThat(regrasDa("D0269")).contains("A05");
    assertThat(regrasDa("D0188")).contains("A06");

    // Obra da cobertura (pagamentoEmPartes) não dispara A06.
    assertThat(regrasDa("D0366")).doesNotContain("A06");

    // Sequência de código avançou acima de D0553.
    assertThat(despesas.proximoNumeroCodigo()).isGreaterThan(553);
  }

  private List<String> regrasDa(String codigo) {
    Despesa d = despesas.findByCodigo(codigo).orElseThrow();
    return alertas.findDetalhadosPorDespesa(d.getId()).stream().map(Alerta::getRegra).toList();
  }
}
