package br.com.condominio.financeiro.relatorio;

import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.usuario.Acao;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** Telas de relatórios e exportação PDF da gestão (FINANCEIRO, SÍNDICO, REVISOR e ADMIN). */
@Controller
@RequestMapping("/relatorios")
@PreAuthorize("hasAnyRole('FINANCEIRO', 'SINDICO', 'REVISOR', 'ADMIN')")
class RelatorioController {

  private final PrevistoRealizadoService previstoRealizadoService;
  private final FundoReservaService fundoReservaService;
  private final FornecedoresContratosService fornecedoresContratosService;
  private final ExportacaoService exportacaoService;
  private final VerificadorPerfil verificador;
  private final Clock clock;

  RelatorioController(
      PrevistoRealizadoService previstoRealizadoService,
      FundoReservaService fundoReservaService,
      FornecedoresContratosService fornecedoresContratosService,
      ExportacaoService exportacaoService,
      VerificadorPerfil verificador,
      Clock clock) {
    this.previstoRealizadoService = previstoRealizadoService;
    this.fundoReservaService = fundoReservaService;
    this.fornecedoresContratosService = fornecedoresContratosService;
    this.exportacaoService = exportacaoService;
    this.verificador = verificador;
    this.clock = clock;
  }

  @GetMapping
  String index() {
    verificador.exigirAcao(Acao.VER_RELATORIOS);
    return "redirect:/relatorios/previsto-realizado";
  }

  @GetMapping("/previsto-realizado")
  String previstoRealizado(
      @RequestParam(required = false) String inicio,
      @RequestParam(required = false) String fim,
      Model modelo) {
    YearMonth hojeMes = YearMonth.now(clock);
    YearMonth mesFim = resolverMes(fim, hojeMes);
    YearMonth mesInicio = resolverMes(inicio, mesFim.minusMonths(11));

    RelatorioPrevistoRealizado relatorio = null;
    try {
      relatorio = previstoRealizadoService.gerar(mesInicio, mesFim);
    } catch (CampoInvalidoException e) {
      modelo.addAttribute("erro", e.getMessage());
    }

    modelo.addAttribute("relatorio", relatorio);
    modelo.addAttribute("inicioIso", mesInicio.toString());
    modelo.addAttribute("fimIso", mesFim.toString());
    modelo.addAttribute("mesAtualIso", hojeMes.toString());
    modelo.addAttribute("ultimos12InicioIso", hojeMes.minusMonths(11).toString());
    modelo.addAttribute("ultimos12FimIso", hojeMes.toString());
    modelo.addAttribute("abaAtiva", "previsto-realizado");
    modelo.addAttribute("menuAtivo", "relatorios");
    return "relatorios/previsto-realizado";
  }

  @GetMapping("/fundo-reserva")
  String fundoReserva(
      @RequestParam(required = false) String inicio,
      @RequestParam(required = false) String fim,
      Model modelo) {
    YearMonth hojeMes = YearMonth.now(clock);
    YearMonth mesFim = resolverMes(fim, hojeMes);
    YearMonth mesInicio = resolverMes(inicio, mesFim.minusMonths(11));

    RelatorioFundoReserva relatorio = null;
    try {
      relatorio = fundoReservaService.gerar(mesInicio, mesFim);
    } catch (CampoInvalidoException e) {
      modelo.addAttribute("erro", e.getMessage());
    }

    modelo.addAttribute("relatorio", relatorio);
    modelo.addAttribute("inicioIso", mesInicio.toString());
    modelo.addAttribute("fimIso", mesFim.toString());
    modelo.addAttribute("ultimos12InicioIso", hojeMes.minusMonths(11).toString());
    modelo.addAttribute("ultimos12FimIso", hojeMes.toString());
    modelo.addAttribute("abaAtiva", "fundo-reserva");
    modelo.addAttribute("menuAtivo", "relatorios");
    return "relatorios/fundo-reserva";
  }

  @GetMapping("/fornecedores-contratos")
  String fornecedoresContratos(@RequestParam(required = false) String mes, Model modelo) {
    YearMonth mesFim = resolverMes(mes, YearMonth.now(clock));
    RelatorioFornecedoresContratos relatorio = fornecedoresContratosService.gerar(mesFim);

    modelo.addAttribute("relatorio", relatorio);
    modelo.addAttribute("mesIso", mesFim.toString());
    modelo.addAttribute("abaAtiva", "fornecedores-contratos");
    modelo.addAttribute("menuAtivo", "relatorios");
    return "relatorios/fornecedores-contratos";
  }

  @GetMapping("/prestacao-contas.pdf")
  ResponseEntity<byte[]> pdfMensal(@RequestParam(required = false) String mes) {
    YearMonth mesRef = resolverMes(mes, YearMonth.now(clock));
    byte[] pdf = exportacaoService.gerarPdfPrestacaoContas(mesRef);
    String nome = "prestacao-contas-" + mesRef + ".pdf";
    ContentDisposition disposicao =
        ContentDisposition.inline().filename(nome, StandardCharsets.UTF_8).build();
    return ResponseEntity.ok()
        .contentType(MediaType.APPLICATION_PDF)
        .header(HttpHeaders.CONTENT_DISPOSITION, disposicao.toString())
        .body(pdf);
  }

  private static YearMonth resolverMes(String valor, YearMonth padrao) {
    if (valor == null || valor.isBlank()) {
      return padrao;
    }
    try {
      return YearMonth.parse(valor.trim());
    } catch (DateTimeParseException e) {
      return padrao;
    }
  }
}
