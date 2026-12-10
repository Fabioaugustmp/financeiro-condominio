package br.com.condominio.financeiro.relatorio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.fornecedor.Fornecedor;
import br.com.condominio.financeiro.comum.AcessoNegadoException;
import br.com.condominio.financeiro.comum.Formatadores;
import br.com.condominio.financeiro.comum.lista.ConsultaLista;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaRepository;
import br.com.condominio.financeiro.despesa.DespesaService;
import br.com.condominio.financeiro.despesa.FiltroDespesas;
import br.com.condominio.financeiro.despesa.FormaPagamento;
import br.com.condominio.financeiro.despesa.OrigemRecurso;
import br.com.condominio.financeiro.despesa.StatusDespesa;
import br.com.condominio.financeiro.entrada.Entrada;
import br.com.condominio.financeiro.entrada.EntradaRepository;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixo;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

/** Testes unitários do {@link ExportacaoService}: CSV escapado com BOM e PDF com acentos pt-BR. */
@ExtendWith(MockitoExtension.class)
class ExportacaoServiceTest {

  @Mock DespesaService despesaService;
  @Mock DespesaRepository despesas;
  @Mock EntradaRepository entradas;
  @Mock PrevistoRealizadoService previstoRealizadoService;

  private UsuarioAtualFixo usuarioAtual;
  private ExportacaoService service;

  @BeforeEach
  void setUp() {
    usuarioAtual = new UsuarioAtualFixo();
    usuarioAtual.definir(Usuario.novo("fin@cond.com", "Financeiro", Perfil.FINANCEIRO));

    ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
    resolver.setPrefix("templates/");
    resolver.setSuffix(".html");
    resolver.setCharacterEncoding("UTF-8");
    SpringTemplateEngine engine = new SpringTemplateEngine();
    engine.setTemplateResolver(resolver);

    service =
        new ExportacaoService(
            despesaService,
            despesas,
            entradas,
            previstoRealizadoService,
            new VerificadorPerfil(usuarioAtual),
            new Formatadores(),
            engine,
            "Residencial Padre Pereira");
  }

  @Test
  void exportaCsvComBomAcentosEEscapeDeVirgulasEAspas() {
    Fornecedor forn = mock(Fornecedor.class);
    when(forn.getNome()).thenReturn("Guardia Administração, Serviços");
    Categoria cat = mock(Categoria.class);
    when(cat.getNome()).thenReturn("Mão de obra terceirizada");

    Despesa d = mock(Despesa.class);
    when(d.getCodigo()).thenReturn("D0524");
    when(d.getCompetencia()).thenReturn(LocalDate.of(2026, 9, 1));
    when(d.getDataPagamento()).thenReturn(LocalDate.of(2026, 10, 16));
    when(d.getVencimento()).thenReturn(LocalDate.of(2026, 10, 16));
    when(d.getFornecedor()).thenReturn(forn);
    when(d.getCategoria()).thenReturn(cat);
    when(d.getDescricao()).thenReturn("Serviço \"mensal\" 09/2026");
    when(d.getNfNumero()).thenReturn("22885");
    when(d.getParcela()).thenReturn(1);
    when(d.getTotalParcelas()).thenReturn(1);
    when(d.getOrigemRecurso()).thenReturn(OrigemRecurso.PREVISAO_ORCAMENTARIA);
    when(d.getFormaPagamento()).thenReturn(FormaPagamento.BOLETO);
    when(d.getStatus()).thenReturn(StatusDespesa.PAGA);
    when(d.getValorLiquido()).thenReturn(new BigDecimal("58093.01"));
    when(d.getIssRetido()).thenReturn(new BigDecimal("3660.55"));
    when(d.getFederalRetido()).thenReturn(new BigDecimal("11457.52"));
    when(d.getValorTotal()).thenReturn(new BigDecimal("73211.08"));

    FiltroDespesas filtro = new FiltroDespesas("2026-09", null, null, null, null, false, null);
    ConsultaLista consulta = ConsultaLista.padrao(FiltroDespesas.ORDENACAO);
    when(despesaService.listarTodasFiltradas(filtro, consulta)).thenReturn(List.of(d));

    byte[] bytes = service.exportarDespesasCsv(filtro, consulta);
    String texto = new String(bytes, StandardCharsets.UTF_8);

    assertThat(texto).startsWith("\uFEFFCódigo,Competência");
    assertThat(texto).contains("\"Guardia Administração, Serviços\"");
    assertThat(texto).contains("Mão de obra terceirizada");
    assertThat(texto).contains("\"Serviço \"\"mensal\"\" 09/2026\"");
    assertThat(texto).contains("\"58.093,01\"");
    assertThat(texto).contains("\"73.211,08\"");
  }

  @Test
  void geraPdfMensalValidoComAcentosEValoresFormatados() throws Exception {
    YearMonth out = YearMonth.of(2026, 10);
    LinhaPrevistoRealizado linha =
        new LinhaPrevistoRealizado(
            1L,
            "Mão de obra terceirizada",
            new BigDecimal("55000.00"),
            new BigDecimal("58093.01"),
            new BigDecimal("3093.01"),
            new BigDecimal("105.6"),
            true,
            List.of());
    RelatorioPrevistoRealizado pr =
        new RelatorioPrevistoRealizado(
            out,
            out,
            List.of(out),
            List.of(linha),
            List.of(),
            new BigDecimal("55000.00"),
            new BigDecimal("58093.01"),
            new BigDecimal("3093.01"),
            new BigDecimal("105.6"));
    when(previstoRealizadoService.calcularSemPerfil(out, out)).thenReturn(pr);

    Fornecedor forn = mock(Fornecedor.class);
    when(forn.getNome()).thenReturn("Água e Esgoto Saneago");
    Categoria cat = mock(Categoria.class);
    when(cat.getNome()).thenReturn("Água e esgoto");
    Despesa d = mock(Despesa.class);
    when(d.getCodigo()).thenReturn("D0525");
    when(d.getDataPagamento()).thenReturn(LocalDate.of(2026, 10, 16));
    when(d.getFornecedor()).thenReturn(forn);
    when(d.getCategoria()).thenReturn(cat);
    when(d.getDescricao()).thenReturn("Consumo de água e manutenção");
    when(d.getOrigemRecurso()).thenReturn(OrigemRecurso.FUNDO_RESERVA);
    when(d.getValorLiquido()).thenReturn(new BigDecimal("8569.55"));
    when(despesas.findPagasDetalhadasNoPeriodo(
            eq(LocalDate.of(2026, 10, 1)), eq(LocalDate.of(2026, 10, 31))))
        .thenReturn(List.of(d));

    Entrada receita = mock(Entrada.class);
    when(receita.isDivida()).thenReturn(false);
    when(receita.getValor()).thenReturn(new BigDecimal("180000.00"));
    Entrada adiantamento = mock(Entrada.class);
    when(adiantamento.isDivida()).thenReturn(true);
    when(adiantamento.getValor()).thenReturn(new BigDecimal("10000.00"));
    when(entradas.findNoPeriodoParaRelatorio(any(), any()))
        .thenReturn(List.of(receita, adiantamento));

    byte[] pdfBytes = service.gerarPdfPrestacaoContas(out);
    assertThat(pdfBytes).isNotEmpty();
    assertThat(new String(pdfBytes, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");

    try (PDDocument doc = Loader.loadPDF(pdfBytes)) {
      String textoPdf = new PDFTextStripper().getText(doc);
      assertThat(textoPdf).contains("Residencial Padre Pereira");
      assertThat(textoPdf).contains("Prestação de contas");
      assertThat(textoPdf).contains("Outubro/2026");
      assertThat(textoPdf).contains("Mão de obra terceirizada");
      assertThat(textoPdf).contains("R$ 58.093,01");
      assertThat(textoPdf).contains("R$ 190.000,00");
      assertThat(textoPdf).contains("R$ 10.000,00 de adiantamento da garantidora");
      assertThat(textoPdf).contains("Água e esgoto");
      assertThat(textoPdf).contains("R$ 8.569,55");
    }
  }

  @Test
  void bloqueiaExportacaoParaLancador() {
    usuarioAtual.definir(Usuario.novo("lanc@cond.com", "Lançador", Perfil.LANCADOR));
    FiltroDespesas filtro = new FiltroDespesas(null, null, null, null, null, false, null);
    assertThatThrownBy(() ->
            service.exportarDespesasCsv(filtro, ConsultaLista.padrao(FiltroDespesas.ORDENACAO)))
        .isInstanceOf(AcessoNegadoException.class);
    assertThatThrownBy(() -> service.gerarPdfPrestacaoContas(YearMonth.of(2026, 10)))
        .isInstanceOf(AcessoNegadoException.class);
  }
}
