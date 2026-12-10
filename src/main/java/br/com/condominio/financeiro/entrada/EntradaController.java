package br.com.condominio.financeiro.entrada;

import br.com.condominio.financeiro.cadastro.conta.Conta;
import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.comum.Formatadores;
import br.com.condominio.financeiro.comum.lista.ConsultaLista;
import br.com.condominio.financeiro.comum.lista.Htmx;
import br.com.condominio.financeiro.comum.lista.PaginaLista;
import br.com.condominio.financeiro.comum.lista.ParametrosLista;
import br.com.condominio.financeiro.usuario.Acao;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.io.IOException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Telas de listagem e lançamento de entradas (FIN-046). */
@Controller
@RequestMapping("/entradas")
class EntradaController {

  private final EntradaService servico;
  private final VerificadorPerfil verificador;
  private final Clock clock;
  private final Formatadores formatadores;

  EntradaController(
      EntradaService servico,
      VerificadorPerfil verificador,
      Clock clock,
      Formatadores formatadores) {
    this.servico = servico;
    this.verificador = verificador;
    this.clock = clock;
    this.formatadores = formatadores;
  }

  /**
   * Lista de entradas com busca, filtros, ordenação e paginação no banco; os totais do topo valem
   * para todo o resultado filtrado (FIN-046, FIN-102).
   */
  @GetMapping
  String lista(
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String mes,
      @RequestParam(required = false) String contaId,
      @RequestParam(required = false) String origem,
      @RequestParam(required = false) String ordem,
      @RequestParam(required = false) String pagina,
      @RequestParam(required = false) String tamanho,
      HttpServletRequest requisicao,
      Model modelo) {
    FiltroEntradas filtro =
        new FiltroEntradas(
            ParametrosLista.competencia(mes),
            ParametrosLista.longo(contaId),
            ParametrosLista.enumeracao(OrigemEntrada.class, origem),
            q);
    ConsultaLista consulta = ConsultaLista.de(q, pagina, tamanho, ordem, FiltroEntradas.ORDENACAO);
    ListaEntradas resultado = servico.pesquisar(filtro, consulta);
    List<Conta> contas = servico.listarContas();
    PaginaLista<Entrada> lista =
        PaginaLista.de(resultado.pagina(), consulta, "/entradas", "resultados-entradas")
            .filtro(
                "mes",
                filtro.competencia() == null ? null : YearMonth.from(filtro.competencia()),
                "Mês",
                formatadores.competencia(filtro.competencia()))
            .filtro(
                "contaId",
                filtro.contaId(),
                "Conta",
                contas.stream()
                    .filter(c -> c.getId().equals(filtro.contaId()))
                    .map(Conta::getNome)
                    .findFirst()
                    .orElse("—"))
            .filtro(
                "origem",
                filtro.origem(),
                "Origem",
                filtro.origem() == null ? null : filtro.origem().getRotulo());
    modelo.addAttribute("filtro", filtro);
    modelo.addAttribute("lista", lista);
    modelo.addAttribute("resumo", resultado);
    modelo.addAttribute("podeLancar", verificador.pode(Acao.LANCAR_ENTRADA));
    if (Htmx.parcial(requisicao)) {
      return "entradas/lista :: resultados";
    }
    modelo.addAttribute("contas", contas);
    modelo.addAttribute("origens", OrigemEntrada.values());
    modelo.addAttribute("menuAtivo", "entradas");
    return "entradas/lista";
  }

  @GetMapping("/nova")
  String nova(Model modelo) {
    verificador.exigirAcao(Acao.LANCAR_ENTRADA);
    EntradaForm form = new EntradaForm();
    LocalDate hoje = LocalDate.now(clock);
    form.setData(hoje);
    form.setCompetencia(YearMonth.from(hoje).toString());
    modelo.addAttribute("form", form);
    return renderizarFormulario(modelo);
  }

  @PostMapping
  String salvar(
      @Valid @ModelAttribute("form") EntradaForm form,
      BindingResult erros,
      Model modelo,
      RedirectAttributes redirecionamento)
      throws IOException {
    verificador.exigirAcao(Acao.LANCAR_ENTRADA);
    if (erros.hasErrors()) {
      return renderizarFormulario(modelo);
    }
    EntradaDados dados;
    try {
      dados = form.paraDados();
    } catch (DateTimeParseException e) {
      erros.rejectValue("competencia", null, "Informe a competência no formato AAAA-MM.");
      return renderizarFormulario(modelo);
    }
    try {
      Entrada salva = servico.lancar(dados);
      redirecionamento.addFlashAttribute("mensagem", "Entrada " + salva.getCodigo() + " lançada.");
      return "redirect:/entradas";
    } catch (CampoInvalidoException e) {
      erros.rejectValue(e.getCampo(), null, e.getMessage());
      return renderizarFormulario(modelo);
    }
  }

  private String renderizarFormulario(Model modelo) {
    modelo.addAttribute("contas", servico.listarContas());
    modelo.addAttribute("formas", FormaRecebimento.values());
    modelo.addAttribute("origens", OrigemEntrada.values());
    modelo.addAttribute("menuAtivo", "entradas");
    return "entradas/nova";
  }
}
