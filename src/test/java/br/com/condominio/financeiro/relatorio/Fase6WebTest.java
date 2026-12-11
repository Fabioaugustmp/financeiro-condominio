package br.com.condominio.financeiro.relatorio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.armazenamento.ArmazenamentoArquivos;
import br.com.condominio.financeiro.armazenamento.ArquivoArmazenado;
import br.com.condominio.financeiro.armazenamento.ArquivoEnviado;
import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.categoria.CategoriaRepository;
import br.com.condominio.financeiro.cadastro.conta.Conta;
import br.com.condominio.financeiro.cadastro.conta.ContaRepository;
import br.com.condominio.financeiro.cadastro.fornecedor.Fornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorDados;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorRepository;
import br.com.condominio.financeiro.cadastro.fornecedor.SituacaoFornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.TipoFornecedor;
import br.com.condominio.financeiro.carga.ImportadorCarga;
import br.com.condominio.financeiro.despesa.Comprovante;
import br.com.condominio.financeiro.despesa.ComprovanteRepository;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaDados;
import br.com.condominio.financeiro.despesa.DespesaRepository;
import br.com.condominio.financeiro.despesa.FormaPagamento;
import br.com.condominio.financeiro.despesa.OrigemRecurso;
import br.com.condominio.financeiro.despesa.TipoComprovante;
import br.com.condominio.financeiro.despesa.TipoGasto;
import br.com.condominio.financeiro.entrada.TransferenciaDados;
import br.com.condominio.financeiro.entrada.TransferenciaInterna;
import br.com.condominio.financeiro.entrada.TransferenciaInternaRepository;
import br.com.condominio.financeiro.fechamento.Fechamento;
import br.com.condominio.financeiro.fechamento.FechamentoRepository;
import br.com.condominio.financeiro.fechamento.SaldoContaFechamento;
import br.com.condominio.financeiro.fechamento.SerializadorSaldosFechamento;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixo;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixoConfig;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Testes integrados e web consolidados da Fase 6: FIN-064 (Fundo de reserva), FIN-065 (Fornecedores
 * e contratos), FIN-066 (CSV e PDF mensal), FIN-067 (Painel público /transparencia) e FIN-068
 * (invariantes de acessibilidade).
 */
@AutoConfigureMockMvc
@Import(UsuarioAtualFixoConfig.class)
class Fase6WebTest extends IntegracaoTest {

  private static final byte[] PDF_MINIMO =
      "%PDF-1.4\n1 0 obj<<>>endobj\ntrailer<<>>\n%%EOF\n".getBytes(StandardCharsets.US_ASCII);

  @Autowired MockMvc mvc;
  @Autowired List<ImportadorCarga> importadores;
  @Autowired FundoReservaService fundoReservaService;
  @Autowired FornecedoresContratosService fornecedoresContratosService;
  @Autowired ContaRepository contas;
  @Autowired CategoriaRepository categorias;
  @Autowired FornecedorRepository fornecedores;
  @Autowired DespesaRepository despesas;
  @Autowired ComprovanteRepository comprovantes;
  @Autowired TransferenciaInternaRepository transferencias;
  @Autowired FechamentoRepository fechamentos;
  @Autowired ArmazenamentoArquivos armazenamento;
  @Autowired UsuarioRepository usuarios;
  @Autowired UsuarioAtualFixo usuarioAtual;
  @Autowired JdbcTemplate jdbc;

  @Test
  @Transactional
  void validaRelatoriosExportacoesPainelPublicoEAcessibilidadeSobreDadosMigrados()
      throws Exception {
    assumeTrue(
        Files.exists(Path.of("dados", "despesas_migradas.csv")),
        "dados/despesas_migradas.csv não está no disco.");

    jdbc.execute("DELETE FROM alerta");
    jdbc.execute("DELETE FROM comprovante");
    jdbc.execute("DELETE FROM lancamento_extrato");
    jdbc.execute("DELETE FROM aprovacao");
    jdbc.execute("DELETE FROM fechamento");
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

    Usuario financeiro =
        usuarios.save(Usuario.novo("fin-f6@condominio.com", "Financeiro Fase6", Perfil.FINANCEIRO));
    Usuario revisor =
        usuarios.save(Usuario.novo("rev-f6@condominio.com", "Revisor Fase6", Perfil.REVISOR));
    Usuario lancador =
        usuarios.save(Usuario.novo("lanc-f6@condominio.com", "Lançador Fase6", Perfil.LANCADOR));

    usuarioAtual.definir(financeiro);

    // -------------------------------------------------------------------------
    // FIN-064: Fundo de reserva (nov/2025 a out/2026 = R$ 153.839,01 nos dados migrados)
    // -------------------------------------------------------------------------
    Conta sicoob = contas.findByNomeIgnoreCase("Sicoob conta corrente").orElseThrow();
    Conta fundo =
        contas.findByNomeIgnoreCase("Aplicação do fundo de reserva (RDC Sicoob)").orElseThrow();
    transferencias.save(
        TransferenciaInterna.nova(
            "T9001",
            fundo,
            sicoob,
            financeiro,
            new TransferenciaDados(
                LocalDate.of(2026, 10, 5),
                LocalDate.of(2026, 10, 1),
                fundo.getId(),
                sicoob.getId(),
                new BigDecimal("13567.00"),
                new BigDecimal("268.66"),
                "Resgate obra cobertura",
                null),
            null));

    RelatorioFundoReserva relFr =
        fundoReservaService.gerar(YearMonth.of(2025, 11), YearMonth.of(2026, 10));
    assertThat(relFr.totalPagoFundoReserva()).isEqualByComparingTo("153839.01");
    assertThat(relFr.totalResgates()).isEqualByComparingTo("13567.00");
    assertThat(relFr.totalTarifasResgate()).isEqualByComparingTo("268.66");

    mvc.perform(get("/relatorios/fundo-reserva").param("inicio", "2025-11").param("fim", "2026-10"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("R$ 153.839,01")))
        .andExpect(content().string(containsString("R$ 13.567,00")))
        .andExpect(content().string(containsString("R$ 268,66")))
        .andExpect(content().string(containsString("R$ 13.835,66")));

    // -------------------------------------------------------------------------
    // FIN-065: Fornecedores e contratos (Guardia: R$ 66.675,00 -> R$ 73.211,08, +9,8%)
    // -------------------------------------------------------------------------
    RelatorioFornecedoresContratos relFc =
        fornecedoresContratosService.gerar(YearMonth.of(2026, 10));
    ResumoContratoRelatorio guardia =
        relFc.contratos().stream()
            .filter(c -> c.fornecedorNome().contains("Guardia"))
            .findFirst()
            .orElseThrow();
    assertThat(guardia.reajusteValorAnterior()).isEqualByComparingTo("66675.00");
    assertThat(guardia.reajusteValorAtual()).isEqualByComparingTo("73211.08");
    assertThat(guardia.reajustePercentual()).isEqualByComparingTo("9.8");

    mvc.perform(get("/relatorios/fornecedores-contratos").param("mes", "2026-10"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("Guardia Administração e Serviços")))
        .andExpect(
            content().string(containsString("R$ 66.675,00 → R$ 73.211,08 (+9,8% em 01/2026)")));

    // -------------------------------------------------------------------------
    // FIN-066: Exportação CSV filtrada e PDF mensal com acentos e valores formatados
    // -------------------------------------------------------------------------
    byte[] csvBytes =
        mvc.perform(get("/despesas/exportar.csv").param("mes", "2026-09"))
            .andExpect(status().isOk())
            .andExpect(header().string("Content-Type", containsString("text/csv")))
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    String csvTexto = new String(csvBytes, StandardCharsets.UTF_8);
    assertThat(csvTexto).startsWith("\uFEFFCódigo,Competência");
    assertThat(csvTexto).contains("Guardia Administração e Serviços");

    byte[] pdfBytes =
        mvc.perform(get("/relatorios/prestacao-contas.pdf").param("mes", "2026-10"))
            .andExpect(status().isOk())
            .andExpect(header().string("Content-Type", containsString("application/pdf")))
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    try (PDDocument doc = Loader.loadPDF(pdfBytes)) {
      String textoPdf = new PDFTextStripper().getText(doc);
      assertThat(textoPdf).contains("Prestação de contas");
      assertThat(textoPdf).contains("Outubro/2026");
      assertThat(textoPdf).contains("R$ 193.074,81");
      assertThat(textoPdf).contains("R$ 8.569,55");
      assertThat(textoPdf).contains("Mão de obra terceirizada");
      assertThat(textoPdf).contains("Água e esgoto");
    }

    // LANCADOR não pode exportar CSV nem PDF
    usuarioAtual.definir(lancador);
    mvc.perform(get("/despesas/exportar.csv")).andExpect(status().isForbidden());
    mvc.perform(get("/relatorios/prestacao-contas.pdf")).andExpect(status().isForbidden());

    // -------------------------------------------------------------------------
    // FIN-067: Painel público (/transparencia) sem usuário, só meses assinados, sem PII
    // -------------------------------------------------------------------------
    Categoria catReembolso = categorias.findByNomeIgnoreCase("Reembolso a moradores").orElseThrow();
    Fornecedor morador =
        fornecedores.save(
            Fornecedor.novo(
                new FornecedorDados(
                    "João Morador Ap 304",
                    "52998224725",
                    TipoFornecedor.MORADOR,
                    catReembolso.getId(),
                    "chave-pix-morador-secreta",
                    SituacaoFornecedor.ATIVO),
                catReembolso,
                SituacaoFornecedor.ATIVO));

    Despesa despMoradorOut =
        despesas.save(
            Despesa.migrada(
                "D9901",
                LocalDate.of(2026, 10, 20),
                morador,
                catReembolso,
                null,
                sicoob,
                new DespesaDados(
                    morador.getId(),
                    catReembolso.getId(),
                    null,
                    "Reembolso lâmpada morador João Ap 304",
                    LocalDate.of(2026, 10, 1),
                    null,
                    null,
                    1,
                    1,
                    LocalDate.of(2026, 10, 20),
                    LocalDate.of(2026, 10, 20),
                    FormaPagamento.PIX,
                    sicoob.getId(),
                    OrigemRecurso.SALDO_EM_CONTA,
                    new BigDecimal("50.00"),
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    TipoGasto.EVENTUAL,
                    null,
                    List.of()),
                new BigDecimal("50.00"),
                null,
                "ACHADO_CONFIDENCIAL_TESTE",
                new BigDecimal("50.00"),
                false));

    ArquivoArmazenado pdfSalvoOut =
        armazenamento.salvar(new ArquivoEnviado("recibo-out.pdf", PDF_MINIMO));
    Comprovante compOut =
        comprovantes.save(Comprovante.deArquivo(despMoradorOut, TipoComprovante.NF, pdfSalvoOut));

    Despesa despSet =
        despesas.save(
            Despesa.migrada(
                "D9902",
                LocalDate.of(2026, 9, 20),
                morador,
                catReembolso,
                null,
                sicoob,
                new DespesaDados(
                    morador.getId(),
                    catReembolso.getId(),
                    null,
                    "Reembolso setembro",
                    LocalDate.of(2026, 9, 1),
                    null,
                    null,
                    1,
                    1,
                    LocalDate.of(2026, 9, 20),
                    LocalDate.of(2026, 9, 20),
                    FormaPagamento.PIX,
                    sicoob.getId(),
                    OrigemRecurso.SALDO_EM_CONTA,
                    new BigDecimal("30.00"),
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    TipoGasto.EVENTUAL,
                    null,
                    List.of()),
                new BigDecimal("30.00"),
                null,
                null,
                new BigDecimal("30.00"),
                false));
    byte[] pdfSetembro =
        "%PDF-1.4\n1 0 obj<< /Title (Setembro) >>endobj\ntrailer<<>>\n%%EOF\n"
            .getBytes(StandardCharsets.US_ASCII);
    ArquivoArmazenado pdfSalvoSet =
        armazenamento.salvar(new ArquivoEnviado("recibo-set.pdf", pdfSetembro));
    Comprovante compSet =
        comprovantes.save(Comprovante.deArquivo(despSet, TipoComprovante.NF, pdfSalvoSet));

    // Limpa usuário em uso: painel público DEVE funcionar sem nenhum usuário escolhido!
    usuarioAtual.limpar();

    // Sem meses assinados ainda: /transparencia abre vazio e ?mes=2026-10 retorna 404
    mvc.perform(get("/transparencia"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("Nenhum mês fechado e assinado")));
    mvc.perform(get("/transparencia").param("mes", "2026-10"))
        .andExpect(status().isNotFound())
        .andExpect(content().string(not(containsString("Financeiro Fase6"))));

    // Fecha setembro SEM assinatura e outubro COM assinatura
    String saldosJson =
        SerializadorSaldosFechamento.serializar(
            List.of(
                new SaldoContaFechamento(
                    sicoob.getId(),
                    sicoob.getNome(),
                    new BigDecimal("21689.26"),
                    new BigDecimal("21689.26"),
                    BigDecimal.ZERO),
                new SaldoContaFechamento(
                    fundo.getId(),
                    fundo.getNome(),
                    new BigDecimal("180000.00"),
                    new BigDecimal("180000.00"),
                    BigDecimal.ZERO)));
    fechamentos.save(
        Fechamento.fechar(
            LocalDate.of(2026, 9, 1),
            financeiro,
            OffsetDateTime.of(2026, 10, 5, 10, 0, 0, 0, ZoneOffset.UTC),
            saldosJson,
            null));
    Fechamento fechOut =
        Fechamento.fechar(
            LocalDate.of(2026, 10, 1),
            financeiro,
            OffsetDateTime.of(2026, 11, 5, 10, 0, 0, 0, ZoneOffset.UTC),
            saldosJson,
            null);
    fechOut.assinar(revisor, OffsetDateTime.of(2026, 11, 6, 14, 0, 0, 0, ZoneOffset.UTC), null);
    fechamentos.save(fechOut);

    // Mês fechado mas não assinado (09/2026) -> 404 e comprovante assinado -> 404
    String urlAssinadaSet =
        armazenamento.urlAssinada(compSet.getArquivoChave(), java.time.Duration.ofMinutes(15));
    mvc.perform(get("/transparencia").param("mes", "2026-09")).andExpect(status().isNotFound());
    mvc.perform(get(urlAssinadaSet)).andExpect(status().isNotFound());

    // Mês assinado (10/2026) -> 200 sem dados pessoais, sem CPF, sem PIX, sem achados
    mvc.perform(get("/transparencia").param("mes", "2026-10"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("Outubro/2026")))
        .andExpect(content().string(containsString("Reembolso a morador")))
        .andExpect(content().string(containsString("R$ 180.000,00")))
        .andExpect(content().string(containsString("Mão de obra terceirizada")))
        .andExpect(content().string(containsString("+9,8%")))
        // FIN-098: cabeçalho e blocos no padrão do Stitch.
        .andExpect(content().string(containsString("Mês fechado e conferido em")))
        .andExpect(content().string(containsString("Para onde vai o dinheiro")))
        .andExpect(content().string(containsString("Ver evolução dos últimos 12 meses")))
        .andExpect(content().string(not(containsString("João Morador Ap 304"))))
        .andExpect(content().string(not(containsString("52998224725"))))
        .andExpect(content().string(not(containsString("529.982.247-25"))))
        .andExpect(content().string(not(containsString("chave-pix-morador-secreta"))))
        .andExpect(content().string(not(containsString("ACHADO_CONFIDENCIAL_TESTE"))))
        .andExpect(content().string(not(containsString("Financeiro Fase6"))));

    // Comprovante de mês assinado abre sem login via URL assinada (FIN-078)
    String urlAssinadaOut =
        armazenamento.urlAssinada(compOut.getArquivoChave(), java.time.Duration.ofMinutes(15));
    mvc.perform(get(urlAssinadaOut))
        .andExpect(status().isOk())
        .andExpect(header().string("Content-Type", containsString("application/pdf")));

    // -------------------------------------------------------------------------
    // FIN-068: Invariantes estruturais de acessibilidade nas telas principais
    // -------------------------------------------------------------------------
    String htmlPublico =
        mvc.perform(get("/transparencia").param("mes", "2026-10"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString(StandardCharsets.UTF_8);
    verificarAcessibilidadeBasica(htmlPublico, "/transparencia");

    usuarioAtual.definir(financeiro);
    for (String rota :
        List.of(
            "/",
            "/despesas",
            "/relatorios/previsto-realizado",
            "/relatorios/fundo-reserva",
            "/relatorios/fornecedores-contratos")) {
      String html =
          mvc.perform(get(rota))
              .andExpect(status().isOk())
              .andReturn()
              .getResponse()
              .getContentAsString(StandardCharsets.UTF_8);
      verificarAcessibilidadeBasica(html, rota);
    }
  }

  private static void verificarAcessibilidadeBasica(String html, String rota) {
    assertThat(html).as("lang pt-BR em %s", rota).contains("lang=\"pt-BR\"");
    assertThat(html).as("skip link em %s", rota).contains("Pular para o conteúdo");
    assertThat(html).as("main landmark em %s", rota).contains("<main id=\"conteudo\"");
    assertThat(html).as("h1 presente em %s", rota).contains("<h1");
    assertThat(html).as("alvos 44px (min-h-11) em %s", rota).contains("min-h-11");
  }
}
