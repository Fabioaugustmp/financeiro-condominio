package br.com.condominio.financeiro.despesa.regras;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.categoria.GrupoCategoria;
import br.com.condominio.financeiro.despesa.FormaPagamento;
import br.com.condominio.financeiro.despesa.OrigemRecurso;
import br.com.condominio.financeiro.despesa.StatusDespesa;
import br.com.condominio.financeiro.despesa.TipoComprovante;
import br.com.condominio.financeiro.despesa.TipoGasto;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Testes unitários da FIN-028 (B07: fundo de reserva), reproduzindo os achados D0004 (dedetização)
 * e D0005 (seguro) de {@code docs/ACHADOS.md}.
 */
class RegraB07FundoReservaTest {

  private final RegraB07FundoReserva b07 = new RegraB07FundoReserva();

  private static ContextoDespesa contexto(
      Categoria categoria,
      OrigemRecurso origem,
      BigDecimal valor,
      List<TipoComprovante> comprovantes) {
    return new ContextoDespesa(
        null,
        null,
        StatusDespesa.LANCADA,
        LocalDate.of(2025, 11, 6),
        null,
        categoria,
        null,
        null,
        "Despesa B07 teste",
        LocalDate.of(2025, 11, 1),
        "55542",
        LocalDate.of(2025, 8, 21),
        3,
        3,
        LocalDate.of(2025, 11, 4),
        LocalDate.of(2025, 11, 4),
        FormaPagamento.BOLETO,
        origem,
        valor,
        BigDecimal.ZERO,
        BigDecimal.ZERO,
        valor,
        TipoGasto.EVENTUAL,
        null,
        comprovantes,
        false);
  }

  @Test
  void b07_D0004_bloqueiaDedetizacaoComFundoDeReservaSemAta() {
    Categoria dedetizacao =
        Categoria.nova("Dedetização e limpeza", GrupoCategoria.ORDINARIA, false);

    List<ViolacaoRegra> violacoes =
        b07.avaliar(
            contexto(
                dedetizacao,
                OrigemRecurso.FUNDO_RESERVA,
                new BigDecimal("665.00"),
                List.of(TipoComprovante.NF, TipoComprovante.BOLETO)));

    assertThat(b07.codigo()).isEqualTo("B07");
    assertThat(violacoes).hasSize(1);
    assertThat(violacoes.get(0).regra()).isEqualTo("B07");
    assertThat(violacoes.get(0).campo()).isEqualTo("origemRecurso");
    assertThat(violacoes.get(0).mensagem()).contains("Dedetização e limpeza").contains("ata");
  }

  @Test
  void b07_D0005_bloqueiaSeguroComFundoDeReservaSemAta() {
    Categoria seguro = Categoria.nova("Seguro", GrupoCategoria.ORDINARIA, false);

    List<ViolacaoRegra> violacoes =
        b07.avaliar(
            contexto(
                seguro,
                OrigemRecurso.FUNDO_RESERVA,
                new BigDecimal("1528.43"),
                List.of(TipoComprovante.BOLETO)));

    assertThat(violacoes).extracting(ViolacaoRegra::campo).containsExactly("origemRecurso");
  }

  @Test
  void b07_D0004_D0005_passaQuandoAtaEstaAnexada() {
    Categoria dedetizacao =
        Categoria.nova("Dedetização e limpeza", GrupoCategoria.ORDINARIA, false);
    Categoria seguro = Categoria.nova("Seguro", GrupoCategoria.ORDINARIA, false);

    assertThat(
            b07.avaliar(
                contexto(
                    dedetizacao,
                    OrigemRecurso.FUNDO_RESERVA,
                    new BigDecimal("665.00"),
                    List.of(TipoComprovante.NF, TipoComprovante.ATA))))
        .isEmpty();
    assertThat(
            b07.avaliar(
                contexto(
                    seguro,
                    OrigemRecurso.FUNDO_RESERVA,
                    new BigDecimal("1528.43"),
                    List.of(TipoComprovante.BOLETO, TipoComprovante.ATA))))
        .isEmpty();
  }

  @Test
  void b07_passaQuandoCategoriaPermiteFundoDeReservaOuQuandoOrigemEhOutra() {
    Categoria manutencao = Categoria.nova("Manutenção hidráulica", GrupoCategoria.MANUTENCAO, true);
    Categoria dedetizacao =
        Categoria.nova("Dedetização e limpeza", GrupoCategoria.ORDINARIA, false);

    assertThat(
            b07.avaliar(
                contexto(
                    manutencao,
                    OrigemRecurso.FUNDO_RESERVA,
                    new BigDecimal("1498.00"),
                    List.of(TipoComprovante.NF))))
        .isEmpty();
    assertThat(
            b07.avaliar(
                contexto(
                    dedetizacao,
                    OrigemRecurso.PREVISAO_ORCAMENTARIA,
                    new BigDecimal("665.00"),
                    List.of(TipoComprovante.NF))))
        .isEmpty();
    assertThat(
            b07.avaliar(
                contexto(
                    dedetizacao,
                    OrigemRecurso.SALDO_EM_CONTA,
                    new BigDecimal("665.00"),
                    List.of(TipoComprovante.NF))))
        .isEmpty();
  }
}
