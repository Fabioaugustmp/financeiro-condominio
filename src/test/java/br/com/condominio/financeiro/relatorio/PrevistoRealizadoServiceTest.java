package br.com.condominio.financeiro.relatorio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.orcamento.Orcamento;
import br.com.condominio.financeiro.cadastro.orcamento.OrcamentoRepository;
import br.com.condominio.financeiro.comum.AcessoNegadoException;
import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaRepository;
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

/** Testes unitários do {@link PrevistoRealizadoService} (FIN-063). */
@ExtendWith(MockitoExtension.class)
class PrevistoRealizadoServiceTest {

  @Mock DespesaRepository despesas;
  @Mock OrcamentoRepository orcamentos;

  private UsuarioAtualFixo usuarioAtual;
  private PrevistoRealizadoService service;

  @BeforeEach
  void setUp() {
    usuarioAtual = new UsuarioAtualFixo();
    usuarioAtual.definir(Usuario.novo("fin@cond.com", "Financeiro", Perfil.FINANCEIRO));
    service =
        new PrevistoRealizadoService(despesas, orcamentos, new VerificadorPerfil(usuarioAtual));
  }

  @Test
  void calculaPrevistoRealizadoDiferencaEPercentualPorCategoriaEMes() {
    YearMonth inicio = YearMonth.of(2025, 12);
    YearMonth fim = YearMonth.of(2026, 1);

    Categoria agua = categoriaMock(1L, "Água e esgoto");
    Categoria gas = categoriaMock(2L, "Gás");
    Categoria jardim = categoriaMock(3L, "Jardinagem");

    Orcamento orcAguaDez = orcamentoMock(2025, 12, agua, "1000.00");
    Orcamento orcAguaJan = orcamentoMock(2026, 1, agua, "1000.00");
    Orcamento orcJardimJan = orcamentoMock(2026, 1, jardim, "500.00");
    when(orcamentos.findNoPeriodo(202512, 202601))
        .thenReturn(List.of(orcAguaDez, orcAguaJan, orcJardimJan));

    Despesa despAguaDez =
        despesaMock(agua, LocalDate.of(2025, 12, 10), LocalDate.of(2025, 12, 1), "1200.00");
    Despesa despAguaJan =
        despesaMock(agua, LocalDate.of(2026, 1, 12), LocalDate.of(2026, 1, 1), "900.00");
    // Sem dataPagamento (ex.: migrada com data inválida) usa competência
    Despesa despGasJan = despesaMock(gas, null, LocalDate.of(2026, 1, 1), "250.00");
    when(despesas.findPagasParaRelatorioNoPeriodo(
            LocalDate.of(2025, 12, 1), LocalDate.of(2026, 1, 31)))
        .thenReturn(List.of(despAguaDez, despAguaJan, despGasJan));

    RelatorioPrevistoRealizado rel = service.gerar(inicio, fim);

    assertThat(rel.meses()).containsExactly(YearMonth.of(2025, 12), YearMonth.of(2026, 1));
    assertThat(rel.totalPrevisto()).isEqualByComparingTo("2500.00");
    assertThat(rel.totalRealizado()).isEqualByComparingTo("2350.00");
    assertThat(rel.totalDiferenca()).isEqualByComparingTo("-150.00");
    assertThat(rel.totalPercentualRealizado()).isEqualByComparingTo("94.0");

    assertThat(rel.linhasPorCategoria()).hasSize(3);
    // Ordenado por realizado desc: Água (2100), Gás (250), Jardinagem (0)
    LinhaPrevistoRealizado linhaAgua = rel.linhasPorCategoria().get(0);
    assertThat(linhaAgua.categoriaNome()).isEqualTo("Água e esgoto");
    assertThat(linhaAgua.previsto()).isEqualByComparingTo("2000.00");
    assertThat(linhaAgua.realizado()).isEqualByComparingTo("2100.00");
    assertThat(linhaAgua.diferenca()).isEqualByComparingTo("100.00");
    assertThat(linhaAgua.percentualRealizado()).isEqualByComparingTo("105.0");
    assertThat(linhaAgua.acimaDoPrevisto()).isTrue();
    assertThat(linhaAgua.meses()).hasSize(2);
    assertThat(linhaAgua.meses().get(0).acimaDoPrevisto()).isTrue();
    assertThat(linhaAgua.meses().get(1).acimaDoPrevisto()).isFalse();

    LinhaPrevistoRealizado linhaGas = rel.linhasPorCategoria().get(1);
    assertThat(linhaGas.categoriaNome()).isEqualTo("Gás");
    assertThat(linhaGas.previsto()).isEqualByComparingTo("0.00");
    assertThat(linhaGas.realizado()).isEqualByComparingTo("250.00");
    assertThat(linhaGas.percentualRealizado()).isNull();
    assertThat(linhaGas.acimaDoPrevisto()).isFalse();

    LinhaPrevistoRealizado linhaJardim = rel.linhasPorCategoria().get(2);
    assertThat(linhaJardim.categoriaNome()).isEqualTo("Jardinagem");
    assertThat(linhaJardim.previsto()).isEqualByComparingTo("500.00");
    assertThat(linhaJardim.realizado()).isEqualByComparingTo("0.00");
    assertThat(linhaJardim.percentualRealizado()).isEqualByComparingTo("0.0");

    assertThat(rel.totaisPorMes()).hasSize(2);
    assertThat(rel.totaisPorMes().get(0).realizado()).isEqualByComparingTo("1200.00");
    assertThat(rel.totaisPorMes().get(1).realizado()).isEqualByComparingTo("1150.00");
  }

  @Test
  void validaPeriodoEPermissaoDeAcesso() {
    assertThatThrownBy(() -> service.gerar(null, YearMonth.of(2026, 10)))
        .isInstanceOf(CampoInvalidoException.class);
    assertThatThrownBy(() -> service.gerar(YearMonth.of(2026, 10), YearMonth.of(2026, 9)))
        .isInstanceOf(CampoInvalidoException.class)
        .hasMessageContaining("anterior");
    assertThatThrownBy(() -> service.gerar(YearMonth.of(2024, 1), YearMonth.of(2026, 10)))
        .isInstanceOf(CampoInvalidoException.class)
        .hasMessageContaining("24 meses");

    usuarioAtual.definir(Usuario.novo("lanc@cond.com", "Lançador", Perfil.LANCADOR));
    assertThatThrownBy(() -> service.gerar(YearMonth.of(2026, 10), YearMonth.of(2026, 10)))
        .isInstanceOf(AcessoNegadoException.class);

    // calcularSemPerfil não exige usuário logado (usado pelo painel público)
    usuarioAtual.limpar();
    when(orcamentos.findNoPeriodo(202610, 202610)).thenReturn(List.of());
    when(despesas.findPagasParaRelatorioNoPeriodo(
            LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31)))
        .thenReturn(List.of());
    RelatorioPrevistoRealizado publico =
        service.calcularSemPerfil(YearMonth.of(2026, 10), YearMonth.of(2026, 10));
    assertThat(publico.totalRealizado()).isEqualByComparingTo("0.00");
  }

  private static Categoria categoriaMock(Long id, String nome) {
    Categoria c = mock(Categoria.class);
    when(c.getId()).thenReturn(id);
    when(c.getNome()).thenReturn(nome);
    return c;
  }

  private static Orcamento orcamentoMock(int ano, int mes, Categoria cat, String valor) {
    Orcamento o = mock(Orcamento.class);
    when(o.getAno()).thenReturn(ano);
    when(o.getMes()).thenReturn(mes);
    when(o.getCategoria()).thenReturn(cat);
    when(o.getValorPrevisto()).thenReturn(new BigDecimal(valor));
    return o;
  }

  private static Despesa despesaMock(
      Categoria cat, LocalDate dataPag, LocalDate competencia, String valor) {
    Despesa d = mock(Despesa.class);
    when(d.getCategoria()).thenReturn(cat);
    when(d.getDataPagamento()).thenReturn(dataPag);
    if (dataPag == null) {
      when(d.getCompetencia()).thenReturn(competencia);
    }
    when(d.getValorLiquido()).thenReturn(new BigDecimal(valor));
    return d;
  }
}
