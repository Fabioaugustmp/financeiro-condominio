package br.com.condominio.financeiro.cadastro.alcada;

import br.com.condominio.financeiro.armazenamento.ArquivoEnviado;
import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.usuario.Acao;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Alçada vigente, histórico e nova alçada. Quem não é FINANCEIRO só vê. */
@Controller
@RequestMapping("/cadastros/alcada")
class AlcadaController {

  private final AlcadaService servico;
  private final VerificadorPerfil verificador;

  AlcadaController(AlcadaService servico, VerificadorPerfil verificador) {
    this.servico = servico;
    this.verificador = verificador;
  }

  @GetMapping
  String tela(Model modelo) {
    modelo.addAttribute("vigente", servico.vigente().orElse(null));
    modelo.addAttribute("historico", servico.historico());
    modelo.addAttribute("podeEditar", verificador.pode(Acao.EDITAR_CADASTROS));
    modelo.addAttribute("menuAtivo", "alcada");
    return "cadastros/alcada/tela";
  }

  @PostMapping
  String nova(
      @RequestParam BigDecimal limiteUmaAprovacao,
      @RequestParam BigDecimal limiteAssembleia,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate vigenteDesde,
      @RequestParam(required = false) MultipartFile ata,
      RedirectAttributes redirecionamento)
      throws IOException {
    try {
      ArquivoEnviado arquivo =
          ata == null || ata.isEmpty()
              ? null
              : new ArquivoEnviado(ata.getOriginalFilename(), ata.getBytes());
      servico.novaAlcada(limiteUmaAprovacao, limiteAssembleia, vigenteDesde, arquivo);
    } catch (CampoInvalidoException e) {
      redirecionamento.addFlashAttribute("erro", e.getMessage());
      return "redirect:/cadastros/alcada";
    }
    redirecionamento.addFlashAttribute(
        "mensagem", "Nova alçada registrada. A anterior continua no histórico.");
    return "redirect:/cadastros/alcada";
  }
}
