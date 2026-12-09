package br.com.condominio.financeiro.relatorio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.contrato.Contrato;
import br.com.condominio.financeiro.cadastro.contrato.ContratoRepository;
import br.com.condominio.financeiro.cadastro.contrato.SituacaoContrato;
import br.com.condominio.financeiro.cadastro.fornecedor.Fornecedor;
import br.com.condominio.financeiro.comum.AcessoNegadoException;
import br.com.condominio.financeiro.comum.Formatadores;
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

/** Testes unitários do {@link FornecedoresContratosService} (FIN-065). */
@ExtendWith(MockitoExtension.class)
class FornecedoresContratosServiceTest {

  @Mock DespesaRepository despesas;
  @Mock ContratoRepository contratos;

  private UsuarioAtualFixo usuarioAtual;
  private FornecedoresContratosService service;

  @BeforeEach
  void setUp() {
    usuarioAtual = new UsuarioAtualFixo();
    usuarioAtual.definir(Usuario.novo("fin@cond.com", "Financeiro", Perfil.FINANCEIRO));
    service =
        new FornecedoresContratosService(
            despesas, contratos, new VerificadorPerfil(usuarioAtual), new Formatadores());
  }

  @Test
  void calculaGastoPorFornecedorReajusteGuardiaEParcelasRestantes() {
    Fornecedor guardia = mock(Fornecedor.class);
    when(guardia.getId()).thenReturn(1L);
    when(guardia.getNome()).thenReturn("Guardia Administração e Serviços");

    Fornecedor newline = mock(Fornecedor.class);
    when(newline.getId()).thenReturn(2L);
    when(newline.getNome()).thenReturn("New Line Segurança");

    Categoria catMao = mock(Categoria.class);
    when(catMao.getNome()).thenReturn("Mão de obra terceirizada");
    Categoria catSeg = mock(Categoria.class);
    when(catSeg.getNome()).thenReturn("Segurança e monitoramento");

    Contrato cGuardia = mock(Contrato.class);
    when(cGuardia.getId()).thenReturn(10L);
    when(cGuardia.getFornecedor()).thenReturn(guardia);
    when(cGuardia.getObjeto()).thenReturn("Mão de obra");
    when(cGuardia.getCategoria()).thenReturn(catMao);
    when(cGuardia.getSituacao()).thenReturn(SituacaoContrato.VIGENTE);
    when(cGuardia.getValorMensalReferencia()).thenReturn(new BigDecimal("73211.08"));
    when(cGuardia.getParcelasTotais()).thenReturn(null);
    when(cGuardia.isPagamentoEmPartes()).thenReturn(false);

    Contrato cNewLine = mock(Contrato.class);
    when(cNewLine.getId()).thenReturn(20L);
    when(cNewLine.getFornecedor()).thenReturn(newline);
    when(cNewLine.getObjeto()).thenReturn("Monitoramento");
    when(cNewLine.getCategoria()).thenReturn(catSeg);
    when(cNewLine.getSituacao()).thenReturn(SituacaoContrato.VIGENTE);
    when(cNewLine.getValorMensalReferencia()).thenReturn(new BigDecimal("6500.00"));
    when(cNewLine.getParcelasTotais()).thenReturn(36);
    when(cNewLine.getIndiceReajuste()).thenReturn("IPCA");
    when(cNewLine.getDataBaseReajuste()).thenReturn(LocalDate.of(2026, 1, 1));
    when(cNewLine.isPagamentoEmPartes()).thenReturn(false);

    Despesa gDez =
        despesaContrato(cGuardia, guardia, LocalDate.of(2025, 12, 1), 1, "52906.61", "66675.00");
    Despesa gJan =
        despesaContrato(cGuardia, guardia, LocalDate.of(2026, 1, 1), 1, "58093.01", "73211.08");
    Despesa nOut =
        despesaContrato(cNewLine, newline, LocalDate.of(2026, 10, 1), 22, "6067.75", "6500.00");

    when(despesas.findPagasDetalhadasNoPeriodo(
            LocalDate.of(2025, 11, 1), LocalDate.of(2026, 10, 31)))
        .thenReturn(List.of(gDez, gJan, nOut));
    when(contratos.findTodosDetalhados()).thenReturn(List.of(cGuardia, cNewLine));
    when(despesas.findPagasDeContratosOrdenadasCronologicamente())
        .thenReturn(List.of(gDez, gJan, nOut));

    RelatorioFornecedoresContratos rel = service.gerar(YearMonth.of(2026, 10));

    assertThat(rel.totalGasto12Meses()).isEqualByComparingTo("117067.37");
    assertThat(rel.fornecedores()).hasSize(2);
    assertThat(rel.fornecedores().get(0).fornecedorNome())
        .isEqualTo("Guardia Administração e Serviços");
    assertThat(rel.fornecedores().get(0).quantidadeDespesas()).isEqualTo(2);

    ResumoContratoRelatorio rGuardia = rel.contratos().get(0);
    assertThat(rGuardia.reajusteValorAnterior()).isEqualByComparingTo("66675.00");
    assertThat(rGuardia.reajusteValorAtual()).isEqualByComparingTo("73211.08");
    assertThat(rGuardia.reajustePercentual()).isEqualByComparingTo("9.8");
    assertThat(rGuardia.reajusteObservadoTexto())
        .isEqualTo("R$ 66.675,00 → R$ 73.211,08 (+9,8% em 01/2026)");
    assertThat(rGuardia.reajusteSemRegistro()).isTrue();
    assertThat(rGuardia.parcelasRestantes()).isNull();

    ResumoContratoRelatorio rNewLine = rel.contratos().get(1);
    assertThat(rNewLine.reajusteObservadoTexto()).isEqualTo("Sem reajuste observado");
    assertThat(rNewLine.reajusteRegistradoTexto()).isEqualTo("IPCA · data-base 01/01/2026");
    assertThat(rNewLine.reajusteSemRegistro()).isFalse();
    assertThat(rNewLine.parcelasPagas()).isEqualTo(22);
    assertThat(rNewLine.parcelasRestantes()).isEqualTo(14);
  }

  @Test
  void bloqueiaLancadorEPermiteConsultaPublicaDeContratosVigentes() {
    usuarioAtual.definir(Usuario.novo("lanc@cond.com", "Lançador", Perfil.LANCADOR));
    assertThatThrownBy(() -> service.gerar(YearMonth.of(2026, 10)))
        .isInstanceOf(AcessoNegadoException.class);

    usuarioAtual.limpar();
    when(contratos.findTodosDetalhados()).thenReturn(List.of());
    when(despesas.findPagasDeContratosOrdenadasCronologicamente()).thenReturn(List.of());
    assertThat(service.listarContratosVigentesSemPerfil()).isEmpty();
  }

  private static Despesa despesaContrato(
      Contrato c, Fornecedor f, LocalDate comp, int parcela, String liq, String total) {
    Despesa d = mock(Despesa.class);
    lenient().when(d.getContrato()).thenReturn(c);
    lenient().when(d.getFornecedor()).thenReturn(f);
    lenient().when(d.getCompetencia()).thenReturn(comp);
    lenient().when(d.getParcela()).thenReturn(parcela);
    lenient().when(d.getValorLiquido()).thenReturn(new BigDecimal(liq));
    lenient().when(d.getValorTotal()).thenReturn(new BigDecimal(total));
    return d;
  }
}
