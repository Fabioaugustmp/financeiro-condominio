package br.com.condominio.financeiro.extrato;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/**
 * Testes da FIN-049: leitura de OFX 1.x (SGML) e OFX 2.x (XML) em ISO-8859-1 e UTF-8, incluindo
 * crédito, débito, memo com acento, valores com ponto/vírgula, data com fuso e {@code LEDGERBAL}.
 */
class OfxParserTest {

  private final OfxParser parser = new OfxParser();

  @Test
  void leFixtureSgmlComVirgulaDecimalEFusoHorario() throws IOException {
    byte[] bytes = lerFixture("ofx/sicoob-sgml.ofx");
    OfxExtrato extrato = parser.parse(bytes);

    assertThat(extrato.acctId()).isEqualTo("12345-6");
    assertThat(extrato.dataInicio()).isEqualTo(LocalDate.of(2026, 10, 1));
    assertThat(extrato.dataFim()).isEqualTo(LocalDate.of(2026, 10, 31));
    assertThat(extrato.saldoFinal()).isEqualByComparingTo("28450.25");
    assertThat(extrato.dataSaldoFinal()).isEqualTo(LocalDate.of(2026, 10, 31));
    assertThat(extrato.transacoes()).hasSize(2);

    OfxTransacao credito = extrato.transacoes().get(0);
    assertThat(credito.fitid()).isEqualTo("20261005001");
    assertThat(credito.data()).isEqualTo(LocalDate.of(2026, 10, 5));
    assertThat(credito.valor()).isEqualByComparingTo("15200.50");
    assertThat(credito.isEntrada()).isTrue();
    assertThat(credito.descricaoCombinada())
        .isEqualTo("ASSISCON GARANTIDORA - REPASSE MENSAL OUTUBRO");

    // 20261016013000[0:GMT] -> 22:30 de 15/10/2026 em America/Sao_Paulo (-03:00).
    OfxTransacao debito = extrato.transacoes().get(1);
    assertThat(debito.fitid()).isEqualTo("20261015002");
    assertThat(debito.data()).isEqualTo(LocalDate.of(2026, 10, 15));
    assertThat(debito.valor()).isEqualByComparingTo("-1250.75");
    assertThat(debito.isSaida()).isTrue();
  }

  @Test
  void leSgmlIso88591ComAcentosEmBytesLatin1() {
    String sgml =
        """
        OFXHEADER:100
        DATA:OFXSGML
        ENCODING:USASCII
        CHARSET:1252
        <OFX>
        <BANKACCTFROM><ACCTID>4340-9</BANKACCTFROM>
        <BANKTRANLIST>
        <STMTTRN>
        <DTPOSTED>20261012090000[-3:BRT]
        <TRNAMT>-350,00
        <FITID>LATIN-1
        <MEMO>Serviço de dedetização e manutenção
        </STMTTRN>
        </BANKTRANLIST>
        <LEDGERBAL><BALAMT>1.234,56<DTASOF>20261012</LEDGERBAL>
        </OFX>
        """;
    byte[] bytesLatin1 = sgml.getBytes(StandardCharsets.ISO_8859_1);
    OfxExtrato extrato = parser.parse(bytesLatin1);

    assertThat(extrato.acctId()).isEqualTo("4340-9");
    assertThat(extrato.saldoFinal()).isEqualByComparingTo("1234.56");
    assertThat(extrato.transacoes()).hasSize(1);
    assertThat(extrato.transacoes().get(0).memo()).isEqualTo("Serviço de dedetização e manutenção");
    assertThat(extrato.transacoes().get(0).valor()).isEqualByComparingTo("-350.00");
  }

  @Test
  void leFixtureXmlUtf8ComEntidadesEAcentos() throws IOException {
    byte[] bytes = lerFixture("ofx/extrato-xml-utf8.ofx");
    OfxExtrato extrato = parser.parse(bytes);

    assertThat(extrato.acctId()).isEqualTo("99887-0");
    assertThat(extrato.saldoFinal()).isEqualByComparingTo("10373.65");
    assertThat(extrato.dataSaldoFinal()).isEqualTo(LocalDate.of(2026, 10, 31));
    assertThat(extrato.transacoes()).hasSize(2);

    OfxTransacao t1 = extrato.transacoes().get(0);
    assertThat(t1.fitid()).isEqualTo("XML-001");
    assertThat(t1.nome()).isEqualTo("PJ BANK & CIA");
    assertThat(t1.memo()).isEqualTo("Reserva de salão de festas");
    assertThat(t1.valor()).isEqualByComparingTo("500.00");

    OfxTransacao t2 = extrato.transacoes().get(1);
    assertThat(t2.fitid()).isEqualTo("XML-002");
    assertThat(t2.memo()).isEqualTo("Débito automático manutenção");
    assertThat(t2.valor()).isEqualByComparingTo("-126.35");
  }

  @Test
  void recusaArquivoVazioOuSemTagOfx() {
    assertThatThrownBy(() -> parser.parse(new byte[0])).isInstanceOf(OfxInvalidoException.class);
    assertThatThrownBy(() -> parser.parse("texto qualquer".getBytes(StandardCharsets.UTF_8)))
        .isInstanceOf(OfxInvalidoException.class);
  }

  private static byte[] lerFixture(String recurso) throws IOException {
    try (InputStream in = OfxParserTest.class.getClassLoader().getResourceAsStream(recurso)) {
      assertThat(in).as("recurso %s", recurso).isNotNull();
      return in.readAllBytes();
    }
  }
}
