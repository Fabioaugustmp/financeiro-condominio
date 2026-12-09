package br.com.condominio.financeiro.relatorio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.conta.Conta;
import br.com.condominio.financeiro.cadastro.conta.TipoConta;
import br.com.condominio.financeiro.cadastro.fornecedor.Fornecedor;
import br.com.condominio.financeiro.comum.AcessoNegadoException;
import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaRepository;
import br.com.condominio.financeiro.despesa.OrigemRecurso;
import br.com.condominio.financeiro.entrada.TransferenciaDados;
import br.com.condominio.financeiro.entrada.TransferenciaInterna;
import br.com.condominio.financeiro.entrada.TransferenciaInternaRepository;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixo;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Testes unitários do {@link FundoReservaService} (FIN-064). */
@ExtendWith(MockitoExtension.class)
class FundoReservaServiceTest {

  @Mock DespesaRepository despesas;
  @Mock TransferenciaInternaRepository transferencias;

  private UsuarioAtualFixo usuarioAtual;
  private FundoReservaService service;

  @BeforeEach
  void setUp() {
    usuarioAtual = new UsuarioAtualFixo();
    usuarioAtual.definir(Usuario.novo("fin@cond.com", "Financeiro", Perfil.FINANCEIRO));
    service =
        new FundoReservaService(despesas, transferencias, new VerificadorPerfil(usuarioAtual));
  }

  @Test
  void consolidaDespesasFundoReservaAplicacoesResgatesETarifas() {
    YearMonth inicio = YearMonth.of(2026, 9);
    YearMonth fim = YearMonth.of(2026, 10);

    Fornecedor forn = mock(Fornecedor.class);
    when(forn.getNome()).thenReturn("BR Consórcios");
    Categoria cat = mock(Categoria.class);
    when(cat.getNome()).thenReturn("Obra cobertura garagem");

    Despesa d1 = mock(Despesa.class);
    when(d1.getId()).thenReturn(1L);
    when(d1.getCodigo()).thenReturn("D0500");
    when(d1.getDataPagamento()).thenReturn(LocalDate.of(2026, 10, 8));
    when(d1.getFornecedor()).thenReturn(forn);
    when(d1.getCategoria()).thenReturn(cat);
    when(d1.getDescricao()).thenReturn("Parcela 23");
    when(d1.getValorLiquido()).thenReturn(new BigDecimal("8569.55"));

    when(despesas.findPagasPorOrigemNoPeriodo(
            OrigemRecurso.FUNDO_RESERVA, LocalDate.of(2026, 9, 1), LocalDate.of(2026, 10, 31)))
        .thenReturn(List.of(d1));

    Conta corrente = contaMock(TipoConta.CORRENTE);
    Conta fundo = contaMock(TipoConta.APLICACAO_FUNDO_RESERVA);
    Conta mp = contaMock(TipoConta.CARTEIRA_DIGITAL);

    TransferenciaInterna aplicacao =
        TransferenciaInterna.nova(
            "T0001",
            corrente,
            fundo,
            null,
            new TransferenciaDados(
                LocalDate.of(2026, 9, 15),
                LocalDate.of(2026, 9, 1),
                1L,
                2L,
                new BigDecimal("10000.00"),
                BigDecimal.ZERO,
                "Aplicação mensal",
                null),
            null);
    TransferenciaInterna resgate =
        TransferenciaInterna.nova(
            "T0002",
            fundo,
            corrente,
            null,
            new TransferenciaDados(
                LocalDate.of(2026, 10, 5),
                LocalDate.of(2026, 10, 1),
                2L,
                1L,
                new BigDecimal("13567.00"),
                new BigDecimal("268.66"),
                "Resgate obra",
                null),
            null);
    // Transferência Sicoob -> Mercado Pago não envolve fundo de reserva e deve ser ignorada
    TransferenciaInterna paraMp =
        TransferenciaInterna.nova(
            "T0003",
            corrente,
            mp,
            null,
            new TransferenciaDados(
                LocalDate.of(2026, 10, 6),
                LocalDate.of(2026, 10, 1),
                1L,
                3L,
                new BigDecimal("200.00"),
                BigDecimal.ZERO,
                "Recarga MP",
                null),
            null);

    when(transferencias.findNoPeriodoDetalhadas(
            LocalDate.of(2026, 9, 1), LocalDate.of(2026, 10, 31)))
        .thenReturn(List.of(resgate, paraMp, aplicacao));

    RelatorioFundoReserva rel = service.gerar(inicio, fim);

    assertThat(rel.totalPagoFundoReserva()).isEqualByComparingTo("8569.55");
    assertThat(rel.totalAplicacoes()).isEqualByComparingTo("10000.00");
    assertThat(rel.totalResgates()).isEqualByComparingTo("13567.00");
    assertThat(rel.totalTarifasResgate()).isEqualByComparingTo("268.66");
    assertThat(rel.totalBrutoResgates()).isEqualByComparingTo("13835.66");
    assertThat(rel.movimentacoes()).hasSize(2);
    assertThat(rel.despesasPagas()).hasSize(1);
    assertThat(rel.porMes()).hasSize(2);
    assertThat(rel.porMes().get(0).aplicacoes()).isEqualByComparingTo("10000.00");
    assertThat(rel.porMes().get(1).pagoFundoReserva()).isEqualByComparingTo("8569.55");
    assertThat(rel.porMes().get(1).resgates()).isEqualByComparingTo("13567.00");
    assertThat(rel.porMes().get(1).tarifasResgate()).isEqualByComparingTo("268.66");
  }

  @Test
  void validaPeriodoEPermissao() {
    assertThatThrownBy(() -> service.gerar(null, YearMonth.of(2026, 10)))
        .isInstanceOf(CampoInvalidoException.class);
    assertThatThrownBy(() -> service.gerar(YearMonth.of(2026, 10), YearMonth.of(2026, 9)))
        .isInstanceOf(CampoInvalidoException.class);
    assertThatThrownBy(() -> service.gerar(YearMonth.of(2024, 1), YearMonth.of(2026, 10)))
        .isInstanceOf(CampoInvalidoException.class);

    usuarioAtual.definir(Usuario.novo("lanc@cond.com", "Lançador", Perfil.LANCADOR));
    assertThatThrownBy(() -> service.gerar(YearMonth.of(2026, 10), YearMonth.of(2026, 10)))
        .isInstanceOf(AcessoNegadoException.class);

    usuarioAtual.limpar();
    when(despesas.findPagasPorOrigemNoPeriodo(
            OrigemRecurso.FUNDO_RESERVA, LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31)))
        .thenReturn(List.of());
    when(transferencias.findNoPeriodoDetalhadas(
            LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31)))
        .thenReturn(List.of());
    assertThat(
            service
                .calcularSemPerfil(YearMonth.of(2026, 10), YearMonth.of(2026, 10))
                .totalPagoFundoReserva())
        .isEqualByComparingTo("0.00");
  }

  private static Conta contaMock(TipoConta tipo) {
    Conta c = mock(Conta.class);
    when(c.getTipo()).thenReturn(tipo);
    return c;
  }
}
