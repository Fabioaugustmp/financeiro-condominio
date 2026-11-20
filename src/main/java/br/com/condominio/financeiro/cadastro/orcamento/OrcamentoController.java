package br.com.condominio.financeiro.cadastro.orcamento;

import br.com.condominio.financeiro.armazenamento.ArquivoEnviado;
import br.com.condominio.financeiro.cadastro.categoria.CategoriaRepository;
import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.usuario.Acao;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Grade do orçamento: 12 meses de uma categoria por vez. */
@Controller
@RequestMapping("/cadastros/orcamento")
class OrcamentoController {

  private final OrcamentoService servico;
  private final CategoriaRepository categorias;
  private final VerificadorPerfil verificador;
  private final Clock clock;

  OrcamentoController(
      OrcamentoService servico,
      CategoriaRepository categorias,
      VerificadorPerfil verificador,
      Clock clock) {
    this.servico = servico;
    this.categorias = categorias;
    this.verificador = verificador;
    this.clock = clock;
  }

  @GetMapping
  String grade(
      @RequestParam(required = false) Integer ano,
      @RequestParam(required = false) Long categoriaId,
      Model modelo) {
    int anoEscolhido = ano != null ? ano : LocalDate.now(clock).getYear();
    modelo.addAttribute("ano", anoEscolhido);
    modelo.addAttribute("categoriaId", categoriaId);
    modelo.addAttribute("categorias", categorias.findAllByOrderByNomeAsc());
    if (categoriaId != null) {
      modelo.addAttribute("valores", servico.valoresDoAno(anoEscolhido, categoriaId));
    }
    modelo.addAttribute("ata", servico.ata(anoEscolhido).orElse(null));
    modelo.addAttribute("podeEditar", verificador.pode(Acao.EDITAR_CADASTROS));
    modelo.addAttribute("menuAtivo", "orcamento");
    return "cadastros/orcamento/grade";
  }

  @PostMapping
  String salvar(
      @RequestParam int ano,
      @RequestParam Long categoriaId,
      @RequestParam Map<String, String> todos,
      @RequestParam(required = false) MultipartFile ata,
      RedirectAttributes redirecionamento)
      throws IOException {
    try {
      Map<Integer, BigDecimal> valores = new HashMap<>();
      for (int mes = 1; mes <= 12; mes++) {
        String texto = todos.get("mes" + mes);
        valores.put(mes, valor(texto));
      }
      servico.salvarGrade(ano, categoriaId, valores);
      if (ata != null && !ata.isEmpty()) {
        servico.anexarAta(ano, new ArquivoEnviado(ata.getOriginalFilename(), ata.getBytes()));
      }
    } catch (CampoInvalidoException e) {
      redirecionamento.addFlashAttribute("erro", e.getMessage());
      return "redirect:/cadastros/orcamento?ano=" + ano + "&categoriaId=" + categoriaId;
    }
    redirecionamento.addFlashAttribute("mensagem", "Orçamento salvo.");
    return "redirect:/cadastros/orcamento?ano=" + ano + "&categoriaId=" + categoriaId;
  }

  /** Aceita "1234,56" e "1234.56"; vazio vira nulo (mês sem alteração). */
  private static BigDecimal valor(String texto) {
    if (texto == null || texto.isBlank()) {
      return null;
    }
    try {
      return new BigDecimal(texto.trim().replace(".", "").replace(',', '.'));
    } catch (NumberFormatException e) {
      throw new CampoInvalidoException("valor", "Use só números, como 1234,56.");
    }
  }
}
