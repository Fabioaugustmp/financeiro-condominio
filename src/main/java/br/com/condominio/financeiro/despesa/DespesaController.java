package br.com.condominio.financeiro.despesa;

import br.com.condominio.financeiro.aprovacao.Aprovacao;
import br.com.condominio.financeiro.aprovacao.AprovacaoService;
import br.com.condominio.financeiro.aprovacao.PainelAprovacao;
import br.com.condominio.financeiro.aprovacao.ResultadoAprovacao;
import br.com.condominio.financeiro.armazenamento.ArquivoEnviado;
import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.comum.Formatadores;
import br.com.condominio.financeiro.comum.lista.ConsultaLista;
import br.com.condominio.financeiro.comum.lista.Htmx;
import br.com.condominio.financeiro.comum.lista.PaginaLista;
import br.com.condominio.financeiro.comum.lista.ParametrosLista;
import br.com.condominio.financeiro.despesa.regras.ValidacaoDespesaException;
import br.com.condominio.financeiro.despesa.regras.ViolacaoRegra;
import br.com.condominio.financeiro.relatorio.ExportacaoService;
import br.com.condominio.financeiro.usuario.Acao;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Tela Nova despesa e fragmentos HTMX de busca e preenchimento automático (FIN-030). */
@Controller
@RequestMapping("/despesas")
class DespesaController {

  private static final Set<String> CAMPOS_FORMULARIO =
      Set.of(
          "fornecedorId",
          "categoriaId",
          "contratoId",
          "descricao",
          "competencia",
          "nfNumero",
          "nfData",
          "parcela",
          "totalParcelas",
          "vencimento",
          "dataPagamento",
          "formaPagamento",
          "contaId",
          "origemRecurso",
          "valorLiquido",
          "issRetido",
          "federalRetido",
          "tipoGasto",
          "justificativaValor");

  private final DespesaService servico;
  private final AprovacaoService aprovacaoService;
  private final AuditoriaDespesaService auditoriaService;
  private final ExportacaoService exportacaoService;
  private final VerificadorPerfil verificador;
  private final Clock clock;
  private final Formatadores formatadores;

  DespesaController(
      DespesaService servico,
      AprovacaoService aprovacaoService,
      AuditoriaDespesaService auditoriaService,
      ExportacaoService exportacaoService,
      VerificadorPerfil verificador,
      Clock clock,
      Formatadores formatadores) {
    this.servico = servico;
    this.aprovacaoService = aprovacaoService;
    this.auditoriaService = auditoriaService;
    this.exportacaoService = exportacaoService;
    this.verificador = verificador;
    this.clock = clock;
    this.formatadores = formatadores;
  }

  /**
   * Lista de despesas (FIN-031, FIN-100): busca, filtros, ordenação por coluna e paginação no
   * banco, com o estado na URL. Requisição HTMX recebe só o fragmento de resultados.
   */
  @GetMapping
  String lista(
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String mes,
      @RequestParam(required = false) String fornecedorId,
      @RequestParam(required = false) String categoriaId,
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String origem,
      @RequestParam(required = false) String comAlerta,
      @RequestParam(required = false) String ordem,
      @RequestParam(required = false) String pagina,
      @RequestParam(required = false) String tamanho,
      HttpServletRequest requisicao,
      Model modelo) {
    FiltroDespesas filtro =
        new FiltroDespesas(
            mes,
            ParametrosLista.longo(fornecedorId),
            ParametrosLista.longo(categoriaId),
            ParametrosLista.enumeracao(StatusDespesa.class, status),
            ParametrosLista.enumeracao(OrigemRecurso.class, origem),
            ParametrosLista.ligado(comAlerta),
            q);
    ConsultaLista consulta = ConsultaLista.de(q, pagina, tamanho, ordem, FiltroDespesas.ORDENACAO);
    Page<ItemListaDespesa> resultado = servico.listar(filtro, consulta);
    FormularioDespesaAux.Opcoes opcoes = servico.opcoesFiltro();
    PaginaLista<ItemListaDespesa> lista =
        PaginaLista.de(resultado, consulta, "/despesas", "resultados-despesas")
            .filtro(
                "mes", filtro.mesValido(), "Mês", formatadores.competencia(filtro.competencia()))
            .filtro(
                "fornecedorId",
                filtro.fornecedorId(),
                "Fornecedor",
                opcoes.fornecedores().stream()
                    .filter(f -> f.getId().equals(filtro.fornecedorId()))
                    .map(f -> f.getNome())
                    .findFirst()
                    .orElse("—"))
            .filtro(
                "categoriaId",
                filtro.categoriaId(),
                "Categoria",
                opcoes.categorias().stream()
                    .filter(c -> c.getId().equals(filtro.categoriaId()))
                    .map(c -> c.getNome())
                    .findFirst()
                    .orElse("—"))
            .filtro(
                "status",
                filtro.status(),
                "Status",
                filtro.status() == null ? null : filtro.status().getRotulo())
            .filtro(
                "origem",
                filtro.origem(),
                "Origem",
                filtro.origem() == null ? null : filtro.origem().getRotulo())
            .filtro("comAlerta", filtro.comAlerta(), "Com alerta");
    modelo.addAttribute("filtro", filtro);
    modelo.addAttribute("lista", lista);
    modelo.addAttribute("podeLancar", verificador.pode(Acao.LANCAR_DESPESA));
    modelo.addAttribute("podeExportar", verificador.pode(Acao.VER_RELATORIOS));
    if (Htmx.parcial(requisicao)) {
      return "despesas/lista :: resultados";
    }
    modelo.addAttribute("fornecedores", opcoes.fornecedores());
    modelo.addAttribute("categorias", opcoes.categorias());
    modelo.addAttribute("todosStatus", StatusDespesa.values());
    modelo.addAttribute("origensRecurso", OrigemRecurso.values());
    modelo.addAttribute("menuAtivo", "despesas");
    return "despesas/lista";
  }

  /** Exporta para CSV o mesmo resultado da lista (filtros, busca e ordem), sem paginação. */
  @GetMapping("/exportar.csv")
  ResponseEntity<byte[]> exportarCsv(
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String mes,
      @RequestParam(required = false) String fornecedorId,
      @RequestParam(required = false) String categoriaId,
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String origem,
      @RequestParam(required = false) String comAlerta,
      @RequestParam(required = false) String ordem) {
    FiltroDespesas filtro =
        new FiltroDespesas(
            mes,
            ParametrosLista.longo(fornecedorId),
            ParametrosLista.longo(categoriaId),
            ParametrosLista.enumeracao(StatusDespesa.class, status),
            ParametrosLista.enumeracao(OrigemRecurso.class, origem),
            ParametrosLista.ligado(comAlerta),
            q);
    ConsultaLista consulta = ConsultaLista.de(q, null, null, ordem, FiltroDespesas.ORDENACAO);
    byte[] csv = exportacaoService.exportarDespesasCsv(filtro, consulta);
    String nome = "despesas" + (mes != null && !mes.isBlank() ? "-" + mes.trim() : "") + ".csv";
    ContentDisposition disposicao =
        ContentDisposition.attachment().filename(nome, StandardCharsets.UTF_8).build();
    return ResponseEntity.ok()
        .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
        .header(HttpHeaders.CONTENT_DISPOSITION, disposicao.toString())
        .body(csv);
  }

  @GetMapping("/{id}")
  String ficha(@PathVariable Long id, Model modelo) {
    FichaDespesa ficha = servico.ficha(id);
    modelo.addAttribute("ficha", ficha);
    modelo.addAttribute("painelAprovacao", aprovacaoService.painelDaDespesa(id));
    modelo.addAttribute("linhaDoTempo", auditoriaService.linhaDoTempo(id));
    modelo.addAttribute("podeResponderAlerta", verificador.pode(Acao.RESPONDER_ALERTA));
    modelo.addAttribute(
        "podeCancelar", verificador.pode(Acao.CANCELAR_DESPESA) && ficha.podeCancelar());
    StatusDespesa statusAtual = ficha.despesa().getStatus();
    modelo.addAttribute(
        "podeAnexarPagamento",
        verificador.pode(Acao.MARCAR_DESPESA_PAGA)
            && (statusAtual == StatusDespesa.APROVADA || statusAtual == StatusDespesa.PAGA));
    modelo.addAttribute("menuAtivo", "despesas");
    return "despesas/ficha";
  }

  @PostMapping("/{id}/comprovante-pagamento")
  String anexarComprovantePagamento(
      @PathVariable Long id,
      @RequestParam(name = "comprovante", required = false) MultipartFile comprovante,
      RedirectAttributes redirecionamento)
      throws IOException {
    ArquivoEnviado arquivo = null;
    if (comprovante != null && !comprovante.isEmpty()) {
      arquivo = new ArquivoEnviado(comprovante.getOriginalFilename(), comprovante.getBytes());
    }
    try {
      servico.anexarComprovantePagamento(id, arquivo);
      redirecionamento.addFlashAttribute("mensagem", "Comprovante de pagamento anexado.");
    } catch (CampoInvalidoException e) {
      redirecionamento.addFlashAttribute("erro", e.getMessage());
    }
    return "redirect:/despesas/" + id;
  }

  @PostMapping("/{id}/aprovar")
  String aprovarNaFicha(
      @PathVariable Long id,
      @RequestHeader(name = "HX-Request", required = false) String htmx,
      Model modelo,
      RedirectAttributes redirecionamento) {
    String mensagem = null;
    String erro = null;
    try {
      ResultadoAprovacao res = aprovacaoService.aprovar(id);
      mensagem =
          res.totalmenteAprovada()
              ? "Despesa " + res.despesa().getCodigo() + " aprovada."
              : "1ª aprovação registrada ("
                  + res.aprovacoesObtidas()
                  + " de "
                  + res.aprovacoesExigidas()
                  + ").";
    } catch (CampoInvalidoException e) {
      erro = e.getMessage();
    }
    if (htmx != null) {
      PainelAprovacao painel = aprovacaoService.painelDaDespesa(id);
      modelo.addAttribute(
          "painelAprovacao", erro != null ? painel.comErro(erro) : painel.comMensagem(mensagem));
      modelo.addAttribute("atualizarSituacao", true);
      return "despesas/ficha :: painelAprovacao";
    }
    if (erro != null) {
      redirecionamento.addFlashAttribute("erro", erro);
    } else {
      redirecionamento.addFlashAttribute("mensagem", mensagem);
    }
    return "redirect:/despesas/" + id;
  }

  @PostMapping("/{id}/recusar")
  String recusarNaFicha(
      @PathVariable Long id,
      @RequestParam(required = false) String motivo,
      @RequestHeader(name = "HX-Request", required = false) String htmx,
      Model modelo,
      RedirectAttributes redirecionamento) {
    String mensagem = null;
    String erro = null;
    try {
      Aprovacao recusa = aprovacaoService.recusar(id, motivo);
      mensagem = "Despesa " + recusa.getDespesa().getCodigo() + " recusada.";
    } catch (CampoInvalidoException e) {
      erro = e.getMessage();
    }
    if (htmx != null) {
      PainelAprovacao painel = aprovacaoService.painelDaDespesa(id);
      modelo.addAttribute(
          "painelAprovacao", erro != null ? painel.comErro(erro) : painel.comMensagem(mensagem));
      modelo.addAttribute("atualizarSituacao", true);
      return "despesas/ficha :: painelAprovacao";
    }
    if (erro != null) {
      redirecionamento.addFlashAttribute("erro", erro);
    } else {
      redirecionamento.addFlashAttribute("mensagem", mensagem);
    }
    return "redirect:/despesas/" + id;
  }

  @PostMapping("/{id}/cancelar")
  String cancelar(
      @PathVariable Long id,
      @RequestParam(required = false) String motivo,
      RedirectAttributes redirecionamento) {
    try {
      Despesa cancelada = servico.cancelar(id, motivo);
      redirecionamento.addFlashAttribute(
          "mensagem", "Despesa " + cancelada.getCodigo() + " cancelada.");
    } catch (CampoInvalidoException e) {
      redirecionamento.addFlashAttribute("erro", e.getMessage());
    }
    return "redirect:/despesas/" + id;
  }

  @GetMapping("/nova")
  String nova(
      @RequestParam(required = false) BigDecimal valor,
      @RequestParam(required = false) LocalDate dataPagamento,
      @RequestParam(required = false) Long contaId,
      @RequestParam(required = false) String descricao,
      Model modelo) {
    DespesaForm form = new DespesaForm();
    form.setCompetencia(
        dataPagamento != null
            ? YearMonth.from(dataPagamento).toString()
            : YearMonth.now(clock).toString());
    if (valor != null) {
      form.setValorLiquido(valor.abs());
    }
    if (dataPagamento != null) {
      form.setDataPagamento(dataPagamento);
      form.setVencimento(dataPagamento);
    }
    if (contaId != null) {
      form.setContaId(contaId);
    }
    if (descricao != null && !descricao.isBlank()) {
      form.setDescricao(descricao.trim());
    }
    modelo.addAttribute("form", form);
    return renderizarFormulario(modelo, form);
  }

  @GetMapping("/nova/fornecedores")
  String buscarFornecedores(
      @RequestParam(name = "buscaFornecedor", required = false) String busca,
      @RequestParam(required = false) Long selecionadoId,
      Model modelo) {
    modelo.addAttribute("fornecedores", servico.buscarFornecedoresParaLancamento(busca));
    modelo.addAttribute("selecionadoId", selecionadoId);
    return "despesas/nova :: opcoesFornecedor";
  }

  @GetMapping("/nova/dados-fornecedor")
  String dadosFornecedor(@RequestParam(required = false) Long fornecedorId, Model modelo) {
    FormularioDespesaAux.SugestaoFornecedor sugestao = servico.sugestaoFornecedor(fornecedorId);
    FormularioDespesaAux.Opcoes opcoes = servico.opcoesFormulario(fornecedorId);
    modelo.addAttribute("categorias", opcoes.categorias());
    modelo.addAttribute("contratos", sugestao.contratos());
    modelo.addAttribute("categoriaSelecionadaId", sugestao.categoriaPadraoId());
    modelo.addAttribute("contratoSelecionadoId", null);
    return "despesas/nova :: blocoCategoriaContrato";
  }

  @GetMapping("/nova/dados-contrato")
  String dadosContrato(@RequestParam(required = false) Long contratoId, Model modelo) {
    FormularioDespesaAux.SugestaoContrato sugestao = servico.sugestaoContrato(contratoId);
    modelo.addAttribute("sugestaoContrato", sugestao);
    return "despesas/nova-contrato";
  }

  @PostMapping
  String salvar(
      @Valid @ModelAttribute("form") DespesaForm form,
      BindingResult erros,
      @RequestParam(defaultValue = "enviar") String acao,
      Model modelo,
      RedirectAttributes redirecionamento)
      throws IOException {
    if (erros.hasErrors()) {
      return renderizarFormulario(modelo, form);
    }
    DespesaDados dados;
    try {
      dados = form.paraDados();
    } catch (DateTimeParseException | NumberFormatException e) {
      erros.rejectValue("competencia", null, "Informe a competência no formato MM/AAAA.");
      return renderizarFormulario(modelo, form);
    }

    try {
      Despesa salva =
          "rascunho".equalsIgnoreCase(acao) ? servico.salvarRascunho(dados) : servico.lancar(dados);
      String msg =
          salva.getStatus() == StatusDespesa.RASCUNHO
              ? "Rascunho " + salva.getCodigo() + " salvo."
              : "Despesa " + salva.getCodigo() + " enviada para aprovação.";
      redirecionamento.addFlashAttribute("mensagem", msg);
      return "redirect:/despesas/nova";
    } catch (ValidacaoDespesaException e) {
      for (ViolacaoRegra v : e.getViolacoes()) {
        registrarErro(erros, v.campo(), v.mensagem());
      }
      return renderizarFormulario(modelo, form);
    } catch (CampoInvalidoException e) {
      registrarErro(erros, e.getCampo(), e.getMessage());
      return renderizarFormulario(modelo, form);
    }
  }

  private static void registrarErro(BindingResult erros, String campo, String mensagem) {
    if ("comprovantes".equals(campo)) {
      erros.rejectValue("arquivo", null, mensagem);
    } else if (CAMPOS_FORMULARIO.contains(campo)) {
      erros.rejectValue(campo, null, mensagem);
    } else {
      erros.reject("validacao", mensagem);
    }
  }

  private String renderizarFormulario(Model modelo, DespesaForm form) {
    FormularioDespesaAux.Opcoes opcoes = servico.opcoesFormulario(form.getFornecedorId());
    modelo.addAttribute("fornecedores", opcoes.fornecedores());
    modelo.addAttribute("categorias", opcoes.categorias());
    modelo.addAttribute("contratos", opcoes.contratos());
    modelo.addAttribute("contas", opcoes.contas());
    modelo.addAttribute("formasPagamento", FormaPagamento.values());
    modelo.addAttribute("origensRecurso", OrigemRecurso.values());
    modelo.addAttribute("tiposGasto", TipoGasto.values());
    modelo.addAttribute("tiposComprovante", TipoComprovante.values());
    modelo.addAttribute("menuAtivo", "nova-despesa");
    return "despesas/nova";
  }
}
