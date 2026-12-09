package br.com.condominio.financeiro.transparencia;

import br.com.condominio.financeiro.comum.RegistroNaoEncontradoException;
import br.com.condominio.financeiro.despesa.Comprovante;
import br.com.condominio.financeiro.despesa.ConteudoComprovante;
import java.nio.charset.StandardCharsets;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/**
 * Painel público de transparência para moradores ({@code /transparencia}), sem login e somente
 * leitura (FIN-067). Meses não assinados retornam 404.
 */
@Controller
@RequestMapping("/transparencia")
class TransparenciaController {

  private final TransparenciaService servico;

  TransparenciaController(TransparenciaService servico) {
    this.servico = servico;
  }

  @GetMapping
  String index(
      @RequestParam(required = false) String mes,
      @RequestParam(required = false) String q,
      Model modelo) {
    YearMonth mesSolicitado = null;
    if (mes != null && !mes.isBlank()) {
      try {
        mesSolicitado = YearMonth.parse(mes.trim());
      } catch (DateTimeParseException e) {
        throw new RegistroNaoEncontradoException(
            "Este mês não está disponível no painel de transparência.");
      }
    }

    PainelPublico painel = servico.montar(mesSolicitado, q);
    modelo.addAttribute("painel", painel);
    modelo.addAttribute("busca", q == null ? "" : q.trim());
    return "transparencia/index";
  }

  @GetMapping("/comprovantes/{id}")
  ResponseEntity<byte[]> abrirComprovante(@PathVariable Long id) {
    ConteudoComprovante arquivo = servico.abrirComprovantePublico(id);
    Comprovante meta = arquivo.comprovante();
    MediaType tipo = tipoMidia(meta.getArquivoTipo());
    String nome =
        meta.getArquivoNome() == null || meta.getArquivoNome().isBlank()
            ? "comprovante-" + id
            : meta.getArquivoNome();
    ContentDisposition disposicao =
        ContentDisposition.inline().filename(nome, StandardCharsets.UTF_8).build();
    return ResponseEntity.ok()
        .contentType(tipo)
        .header(HttpHeaders.CONTENT_DISPOSITION, disposicao.toString())
        .body(arquivo.conteudo());
  }

  /** Mantém a tela 404 do painel público sem menu interno nem seletor de usuários. */
  @ExceptionHandler(RegistroNaoEncontradoException.class)
  ModelAndView naoEncontradoPublico(RegistroNaoEncontradoException e) {
    ModelAndView mv = new ModelAndView("transparencia/nao-encontrado");
    mv.addObject("mensagem", e.getMessage());
    mv.setStatus(HttpStatus.NOT_FOUND);
    return mv;
  }

  private static MediaType tipoMidia(String tipo) {
    if (tipo == null || tipo.isBlank()) {
      return MediaType.APPLICATION_OCTET_STREAM;
    }
    try {
      return MediaType.parseMediaType(tipo);
    } catch (InvalidMediaTypeException e) {
      return MediaType.APPLICATION_OCTET_STREAM;
    }
  }
}
