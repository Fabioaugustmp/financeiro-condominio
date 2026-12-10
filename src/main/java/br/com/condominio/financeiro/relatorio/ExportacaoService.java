package br.com.condominio.financeiro.relatorio;

import br.com.condominio.financeiro.comum.Formatadores;
import br.com.condominio.financeiro.comum.lista.ConsultaLista;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaRepository;
import br.com.condominio.financeiro.despesa.DespesaService;
import br.com.condominio.financeiro.despesa.FiltroDespesas;
import br.com.condominio.financeiro.despesa.OrigemRecurso;
import br.com.condominio.financeiro.entrada.Entrada;
import br.com.condominio.financeiro.entrada.EntradaRepository;
import br.com.condominio.financeiro.usuario.Acao;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;

/**
 * Exportação CSV de despesas filtradas e PDF da prestação de contas mensal a partir de template
 * Thymeleaf com OpenHTMLtoPDF (FIN-066).
 */
@Service
public class ExportacaoService {

  private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");
  private static final String UTF8_BOM = "\uFEFF";

  private final DespesaService despesaService;
  private final DespesaRepository despesas;
  private final EntradaRepository entradas;
  private final PrevistoRealizadoService previstoRealizadoService;
  private final VerificadorPerfil verificador;
  private final Formatadores fmt;
  private final SpringTemplateEngine templateEngine;
  private final String nomeCondominio;

  public ExportacaoService(
      DespesaService despesaService,
      DespesaRepository despesas,
      EntradaRepository entradas,
      PrevistoRealizadoService previstoRealizadoService,
      VerificadorPerfil verificador,
      Formatadores fmt,
      SpringTemplateEngine templateEngine,
      @Value("${condominio.nome:Condomínio}") String nomeCondominio) {
    this.despesaService = despesaService;
    this.despesas = despesas;
    this.entradas = entradas;
    this.previstoRealizadoService = previstoRealizadoService;
    this.verificador = verificador;
    this.fmt = fmt;
    this.templateEngine = templateEngine;
    this.nomeCondominio = nomeCondominio;
  }

  /** Gera CSV UTF-8 (com BOM para Excel) das despesas correspondentes ao filtro atual. */
  @Transactional(readOnly = true)
  public byte[] exportarDespesasCsv(FiltroDespesas filtro, ConsultaLista consulta) {
    verificador.exigirAcao(Acao.VER_RELATORIOS);
    List<Despesa> lista = despesaService.listarTodasFiltradas(filtro, consulta);

    StringBuilder sb = new StringBuilder(UTF8_BOM);
    sb.append(
        "Código,Competência,Data pagamento,Vencimento,Fornecedor,Categoria,Descrição,NF,Parcela,Origem,Forma pagamento,Status,Valor líquido,ISS retido,Federal retido,Valor total\r\n");

    for (Despesa d : lista) {
      sb.append(csv(d.getCodigo())).append(',');
      sb.append(csv(fmt.competencia(d.getCompetencia()))).append(',');
      sb.append(csv(fmt.data(d.getDataPagamento()))).append(',');
      sb.append(csv(fmt.data(d.getVencimento()))).append(',');
      sb.append(csv(d.getFornecedor().getNome())).append(',');
      sb.append(csv(d.getCategoria().getNome())).append(',');
      sb.append(csv(d.getDescricao())).append(',');
      sb.append(csv(d.getNfNumero())).append(',');
      sb.append(csv(d.getParcela() + "/" + d.getTotalParcelas())).append(',');
      sb.append(csv(d.getOrigemRecurso().getRotulo())).append(',');
      sb.append(csv(d.getFormaPagamento().getRotulo())).append(',');
      sb.append(csv(d.getStatus().getRotulo())).append(',');
      sb.append(csv(fmt.numeroDecimal(d.getValorLiquido()))).append(',');
      sb.append(csv(fmt.numeroDecimal(d.getIssRetido()))).append(',');
      sb.append(csv(fmt.numeroDecimal(d.getFederalRetido()))).append(',');
      sb.append(csv(fmt.numeroDecimal(d.getValorTotal()))).append("\r\n");
    }
    return sb.toString().getBytes(StandardCharsets.UTF_8);
  }

  /** Gera o PDF da prestação de contas mensal (resumo, categorias e despesas pagas no mês). */
  @Transactional(readOnly = true)
  public byte[] gerarPdfPrestacaoContas(YearMonth mes) {
    verificador.exigirAcao(Acao.VER_RELATORIOS);
    LocalDate inicio = mes.atDay(1);
    LocalDate fim = mes.atEndOfMonth();

    RelatorioPrevistoRealizado previstoRealizado =
        previstoRealizadoService.calcularSemPerfil(mes, mes);
    List<Despesa> despesasPagas = despesas.findPagasDetalhadasNoPeriodo(inicio, fim);
    List<Entrada> entradasMes = entradas.findNoPeriodoParaRelatorio(inicio, fim);

    BigDecimal totalEntradasReceita = zero();
    BigDecimal totalAdiantamentoGarantidora = zero();
    for (Entrada e : entradasMes) {
      if (e.isDivida()) {
        totalAdiantamentoGarantidora = totalAdiantamentoGarantidora.add(dinheiro(e.getValor()));
      } else {
        totalEntradasReceita = totalEntradasReceita.add(dinheiro(e.getValor()));
      }
    }
    BigDecimal totalEntradasGeral = totalEntradasReceita.add(totalAdiantamentoGarantidora);
    BigDecimal totalFundoReserva =
        despesasPagas.stream()
            .filter(d -> d.getOrigemRecurso() == OrigemRecurso.FUNDO_RESERVA)
            .map(d -> dinheiro(d.getValorLiquido()))
            .reduce(zero(), BigDecimal::add);

    Context contexto = new Context(PT_BR);
    contexto.setVariable("fmt", fmt);
    contexto.setVariable("nomeCondominio", nomeCondominio);
    contexto.setVariable("mes", mes);
    contexto.setVariable("previstoRealizado", previstoRealizado);
    contexto.setVariable("despesas", despesasPagas);
    contexto.setVariable("totalEntradasGeral", totalEntradasGeral);
    contexto.setVariable("totalEntradasReceita", totalEntradasReceita);
    contexto.setVariable("totalAdiantamentoGarantidora", totalAdiantamentoGarantidora);
    contexto.setVariable("totalFundoReserva", totalFundoReserva);

    String xhtml = templateEngine.process("relatorios/pdf-mensal", contexto);
    return renderizarPdfDeHtml(xhtml);
  }

  byte[] renderizarPdfDeHtml(String xhtml) {
    try (ByteArrayOutputStream saida = new ByteArrayOutputStream()) {
      PdfRendererBuilder builder = new PdfRendererBuilder();
      builder.useFastMode();
      builder.withHtmlContent(xhtml, null);
      builder.toStream(saida);
      builder.run();
      return saida.toByteArray();
    } catch (IOException e) {
      throw new UncheckedIOException("Erro ao gerar o PDF da prestação de contas.", e);
    }
  }

  static String csv(String valor) {
    if (valor == null || valor.isEmpty()) {
      return "";
    }
    boolean precisaAspas =
        valor.indexOf(',') >= 0
            || valor.indexOf('"') >= 0
            || valor.indexOf('\n') >= 0
            || valor.indexOf('\r') >= 0;
    if (!precisaAspas) {
      return valor;
    }
    return "\"" + valor.replace("\"", "\"\"") + "\"";
  }

  private static BigDecimal zero() {
    return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
  }

  private static BigDecimal dinheiro(BigDecimal valor) {
    return valor == null ? zero() : valor.setScale(2, RoundingMode.HALF_EVEN);
  }
}
