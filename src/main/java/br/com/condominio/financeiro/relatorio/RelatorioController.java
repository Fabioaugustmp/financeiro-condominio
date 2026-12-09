package br.com.condominio.financeiro.relatorio;

import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.usuario.Acao;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import java.time.Clock;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** Telas de relatórios da gestão (FINANCEIRO, SÍNDICO e REVISOR). */
@Controller
@RequestMapping("/relatorios")
class RelatorioController {

  private final PrevistoRealizadoService previstoRealizadoService;
  private final VerificadorPerfil verificador;
  private final Clock clock;

  RelatorioController(
      PrevistoRealizadoService previstoRealizadoService,
      VerificadorPerfil verificador,
      Clock clock) {
    this.previstoRealizadoService = previstoRealizadoService;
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
