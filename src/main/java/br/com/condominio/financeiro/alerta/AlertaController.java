package br.com.condominio.financeiro.alerta;

import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.comum.lista.ConsultaLista;
import br.com.condominio.financeiro.comum.lista.Htmx;
import br.com.condominio.financeiro.comum.lista.PaginaLista;
import br.com.condominio.financeiro.usuario.Acao;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Telas de visualização e resposta de alertas (FIN-034). */
@Controller
@RequestMapping("/alertas")
class AlertaController {

  private final AlertaService servico;
  private final VerificadorPerfil verificador;

  AlertaController(AlertaService servico, VerificadorPerfil verificador) {
    this.servico = servico;
    this.verificador = verificador;
  }

  /**
   * Lista de alertas com busca, filtros, ordenação e paginação no banco (FIN-034, FIN-100). O
   * endereço antigo {@code ?pendentes=true} continua valendo e vira {@code situacao=pendentes}.
   */
  @GetMapping
  String lista(
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String situacao,
      @RequestParam(name = "pendentes", defaultValue = "false") boolean apenasPendentes,
      @RequestParam(required = false) String regra,
      @RequestParam(required = false) String ordem,
      @RequestParam(required = false) String pagina,
      @RequestParam(required = false) String tamanho,
      HttpServletRequest requisicao,
      Model modelo) {
    String situacaoPedida =
        apenasPendentes && (situacao == null || situacao.isBlank())
            ? FiltroAlertas.PENDENTES
            : situacao;
    FiltroAlertas filtro = new FiltroAlertas(situacaoPedida, regra, q);
    ConsultaLista consulta = ConsultaLista.de(q, pagina, tamanho, ordem, FiltroAlertas.ORDENACAO);
    PaginaLista<Alerta> lista =
        PaginaLista.de(
                servico.pesquisar(filtro, consulta), consulta, "/alertas", "resultados-alertas")
            .filtro(
                "situacao",
                filtro.situacaoValida(),
                "Situação",
                FiltroAlertas.PENDENTES.equals(filtro.situacaoValida())
                    ? "Pendentes de resposta"
                    : "Respondidos")
            .filtro("regra", filtro.regraValida(), "Regra", filtro.regraValida());
    modelo.addAttribute("filtro", filtro);
    modelo.addAttribute("lista", lista);
    modelo.addAttribute("podeResponder", verificador.pode(Acao.RESPONDER_ALERTA));
    if (Htmx.parcial(requisicao)) {
      return "alertas/lista :: resultados";
    }
    modelo.addAttribute("regras", servico.regrasExistentes());
    modelo.addAttribute("menuAtivo", "alertas");
    return "alertas/lista";
  }

  @GetMapping("/{id}/responder")
  String telaResponder(@PathVariable Long id, Model modelo) {
    verificador.exigirAcao(Acao.RESPONDER_ALERTA);
    Alerta alerta = servico.buscar(id);
    return renderizarResponder(modelo, alerta, alerta.getResposta(), null);
  }

  @PostMapping("/{id}/responder")
  String responder(
      @PathVariable Long id,
      @RequestParam(required = false) String resposta,
      Model modelo,
      RedirectAttributes redirecionamento) {
    try {
      servico.responder(id, resposta);
    } catch (CampoInvalidoException e) {
      Alerta alerta = servico.buscar(id);
      return renderizarResponder(modelo, alerta, resposta, e.getMessage());
    }
    redirecionamento.addFlashAttribute("mensagem", "Resposta registrada.");
    return "redirect:/alertas";
  }

  private String renderizarResponder(
      Model modelo, Alerta alerta, String resposta, String erroResposta) {
    modelo.addAttribute("alerta", alerta);
    modelo.addAttribute("resposta", resposta);
    modelo.addAttribute("erroResposta", erroResposta);
    modelo.addAttribute("menuAtivo", "alertas");
    return "alertas/responder";
  }
}
