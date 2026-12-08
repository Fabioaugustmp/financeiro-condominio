package br.com.condominio.financeiro.extrato;

import br.com.condominio.financeiro.comum.CampoInvalidoException;
import java.io.IOException;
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

  @GetMapping
  String index(Model modelo) {
    modelo.addAttribute("contas", importacaoService.listarContas());
    modelo.addAttribute("importacoes", importacaoService.listarImportacoes());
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
