package br.com.condominio.financeiro.despesa;

import br.com.condominio.financeiro.armazenamento.ArquivoEnviado;
import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.comum.lista.ConsultaLista;
import br.com.condominio.financeiro.comum.lista.Htmx;
import br.com.condominio.financeiro.comum.lista.PaginaLista;
import br.com.condominio.financeiro.comum.lista.ParametrosLista;
import br.com.condominio.financeiro.despesa.regras.ValidacaoDespesaException;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.time.Clock;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Tela "A pagar" e ação de marcar despesa aprovada como paga (LANCADOR; FIN-043). */
@Controller
@RequestMapping("/a-pagar")
class PagamentoController {

  private final DespesaService servico;
  private final Clock clock;

  PagamentoController(DespesaService servico, Clock clock) {
    this.servico = servico;
    this.clock = clock;
  }

  /** Fila "A pagar" com busca, filtros, ordenação e paginação no banco (FIN-043, FIN-102). */
  @GetMapping
  String lista(
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String categoriaId,
      @RequestParam(required = false) String vencidas,
      @RequestParam(required = false) String ordem,
      @RequestParam(required = false) String pagina,
      @RequestParam(required = false) String tamanho,
      HttpServletRequest requisicao,
      Model modelo) {
    FiltroAPagar filtro =
        new FiltroAPagar(ParametrosLista.longo(categoriaId), ParametrosLista.ligado(vencidas), q);
    ConsultaLista consulta = ConsultaLista.de(q, pagina, tamanho, ordem, FiltroAPagar.ORDENACAO);
    FormularioDespesaAux.Opcoes opcoes = servico.opcoesFiltro();
    PaginaLista<Despesa> lista =
        PaginaLista.de(
                servico.pesquisarAPagar(filtro, consulta),
                consulta,
                "/a-pagar",
                "resultados-a-pagar")
            .filtro(
                "categoriaId",
                filtro.categoriaId(),
                "Categoria",
                opcoes.categorias().stream()
                    .filter(c -> c.getId().equals(filtro.categoriaId()))
                    .map(c -> c.getNome())
                    .findFirst()
                    .orElse("—"))
            .filtro("vencidas", filtro.apenasVencidas(), "Vencidas");
    modelo.addAttribute("filtro", filtro);
    modelo.addAttribute("lista", lista);
    modelo.addAttribute("contas", servico.listarContasParaPagamento());
    modelo.addAttribute("hoje", LocalDate.now(clock));
    if (Htmx.parcial(requisicao)) {
      return "despesas/a-pagar :: resultados";
    }
    modelo.addAttribute("categorias", opcoes.categorias());
    modelo.addAttribute("menuAtivo", "a-pagar");
    return "despesas/a-pagar";
  }

  /** Volta para a mesma página e filtros da fila depois de pagar; só aceita a própria rota. */
  private static String voltarPara(String voltar) {
    if (voltar != null
        && voltar.startsWith("/a-pagar")
        && !voltar.contains("//")
        && voltar.chars().noneMatch(Character::isISOControl)) {
      return "redirect:" + voltar;
    }
    return "redirect:/a-pagar";
  }

  @PostMapping("/{id}/pagar")
  String pagar(
      @PathVariable Long id,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
          LocalDate dataPagamento,
      @RequestParam(required = false) Long contaId,
      @RequestParam(name = "comprovante", required = false) MultipartFile comprovante,
      @RequestParam(required = false) String voltar,
      RedirectAttributes redirecionamento)
      throws IOException {
    ArquivoEnviado arquivo = null;
    if (comprovante != null && !comprovante.isEmpty()) {
      arquivo = new ArquivoEnviado(comprovante.getOriginalFilename(), comprovante.getBytes());
    }
    try {
      Despesa paga = servico.marcarComoPaga(id, dataPagamento, contaId, arquivo);
      redirecionamento.addFlashAttribute(
          "mensagem", "Despesa " + paga.getCodigo() + " marcada como paga.");
    } catch (CampoInvalidoException e) {
      redirecionamento.addFlashAttribute("erro", e.getMessage());
    } catch (ValidacaoDespesaException e) {
      String msg = e.getViolacoes().isEmpty() ? e.getMessage() : e.getViolacoes().get(0).mensagem();
      redirecionamento.addFlashAttribute("erro", msg);
    }
    return voltarPara(voltar);
  }
}
