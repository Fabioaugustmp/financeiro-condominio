package br.com.condominio.financeiro.extrato;

import br.com.condominio.financeiro.cadastro.conta.Conta;
import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.comum.lista.ConsultaLista;
import br.com.condominio.financeiro.comum.lista.Htmx;
import br.com.condominio.financeiro.comum.lista.PaginaLista;
import br.com.condominio.financeiro.comum.lista.ParametrosLista;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.List;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Tela de upload de extratos OFX e histórico de importações (FINANCEIRO; FIN-050). */
@Controller
@RequestMapping("/extrato")
class ExtratoController {

  private final ImportacaoExtratoService importacaoService;

  ExtratoController(ImportacaoExtratoService importacaoService) {
    this.importacaoService = importacaoService;
  }

  /** Upload e histórico de importações com busca, filtro, ordenação e paginação (FIN-102). */
  @GetMapping
  String index(
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String contaId,
      @RequestParam(required = false) String ordem,
      @RequestParam(required = false) String pagina,
      @RequestParam(required = false) String tamanho,
      HttpServletRequest requisicao,
      Model modelo) {
    FiltroImportacoes filtro = new FiltroImportacoes(ParametrosLista.longo(contaId), q);
    ConsultaLista consulta =
        ConsultaLista.de(q, pagina, tamanho, ordem, FiltroImportacoes.ORDENACAO);
    List<Conta> contas = importacaoService.listarContas();
    PaginaLista<ImportacaoExtrato> lista =
        PaginaLista.de(
                importacaoService.pesquisarImportacoes(filtro, consulta),
                consulta,
                "/extrato",
                "resultados-importacoes")
            .filtro(
                "contaId",
                filtro.contaId(),
                "Conta",
                contas.stream()
                    .filter(c -> c.getId().equals(filtro.contaId()))
                    .map(Conta::getNome)
                    .findFirst()
                    .orElse("—"));
    modelo.addAttribute("filtro", filtro);
    modelo.addAttribute("lista", lista);
    modelo.addAttribute("contas", contas);
    if (Htmx.parcial(requisicao)) {
      return "extrato/index :: resultados";
    }
    modelo.addAttribute("menuAtivo", "extrato");
    return "extrato/index";
  }

  @PostMapping("/importar")
  String importar(
      @RequestParam("arquivo") MultipartFile arquivo,
      @RequestParam(required = false) Long contaId,
      RedirectAttributes redirecionamento)
      throws IOException {
    try {
      ResumoImportacaoExtrato resumo =
          importacaoService.importar(arquivo.getOriginalFilename(), arquivo.getBytes(), contaId);
      redirecionamento.addFlashAttribute(
          "mensagem",
          "Extrato importado ("
              + resumo.importacao().getConta().getNome()
              + "): "
              + resumo.mensagemResumo()
              + ".");
    } catch (CampoInvalidoException e) {
      redirecionamento.addFlashAttribute("erro", e.getMessage());
    }
    return "redirect:/extrato";
  }
}
