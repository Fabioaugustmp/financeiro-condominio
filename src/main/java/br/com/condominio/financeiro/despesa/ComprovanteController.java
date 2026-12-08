package br.com.condominio.financeiro.despesa;

import java.nio.charset.StandardCharsets;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * Entrega autenticada de comprovantes guardados no armazenamento privado (FIN-018/FIN-032). Na fase
 * 7 (FIN-078) a rota evolui para URL assinada.
 */
@Controller
@RequestMapping("/comprovantes")
class ComprovanteController {

  private final DespesaService servico;

  ComprovanteController(DespesaService servico) {
    this.servico = servico;
  }

  @GetMapping("/{id}")
  ResponseEntity<byte[]> abrir(@PathVariable Long id) {
    ConteudoComprovante arquivo = servico.buscarComprovanteParaDownload(id);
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
