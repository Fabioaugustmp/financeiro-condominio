package br.com.condominio.financeiro.painel;

import java.time.Clock;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** Página inicial da gestão com indicadores, pendências por perfil e vencimentos (FIN-062). */
@Controller
class InicioController {

  private final InicioService inicioService;
  private final Clock clock;

  InicioController(InicioService inicioService, Clock clock) {
    this.inicioService = inicioService;
    this.clock = clock;
  }

  @GetMapping("/")
  String inicio(@RequestParam(required = false) String mes, Model modelo) {
    YearMonth mesReferencia = resolverMes(mes);
    PainelInicio painel = inicioService.montar(mesReferencia);

    modelo.addAttribute("painel", painel);
    modelo.addAttribute("mesIso", mesReferencia.toString());
    modelo.addAttribute("mesAnteriorIso", mesReferencia.minusMonths(1).toString());
    modelo.addAttribute("mesProximoIso", mesReferencia.plusMonths(1).toString());
    modelo.addAttribute("errosEspelho", painel.errosEspelho());
    modelo.addAttribute("menuAtivo", "inicio");
    return "inicio";
  }

  private YearMonth resolverMes(String mes) {
    if (mes == null || mes.isBlank()) {
      return YearMonth.now(clock);
    }
    try {
      return YearMonth.parse(mes.trim());
    } catch (DateTimeParseException e) {
      return YearMonth.now(clock);
    }
  }
}
