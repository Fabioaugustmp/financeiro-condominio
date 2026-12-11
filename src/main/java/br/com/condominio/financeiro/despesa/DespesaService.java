package br.com.condominio.financeiro.despesa;

import br.com.condominio.financeiro.alerta.Alerta;
import br.com.condominio.financeiro.alerta.AlertaRepository;
import br.com.condominio.financeiro.alerta.AlertaService;
import br.com.condominio.financeiro.armazenamento.ArmazenamentoArquivos;
import br.com.condominio.financeiro.armazenamento.ArquivoArmazenado;
import br.com.condominio.financeiro.armazenamento.ArquivoEnviado;
import br.com.condominio.financeiro.armazenamento.ArquivoInvalidoException;
import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.categoria.CategoriaRepository;
import br.com.condominio.financeiro.cadastro.conta.Conta;
import br.com.condominio.financeiro.cadastro.conta.ContaRepository;
import br.com.condominio.financeiro.cadastro.contrato.Contrato;
import br.com.condominio.financeiro.cadastro.contrato.ContratoRepository;
import br.com.condominio.financeiro.cadastro.contrato.SituacaoContrato;
import br.com.condominio.financeiro.cadastro.fornecedor.Fornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorRepository;
import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.comum.HistoricoEnvers;
import br.com.condominio.financeiro.comum.RegistroNaoEncontradoException;
import br.com.condominio.financeiro.comum.lista.BuscaTexto;
import br.com.condominio.financeiro.comum.lista.ConsultaLista;
import br.com.condominio.financeiro.despesa.regras.ContextoDespesa;
import br.com.condominio.financeiro.despesa.regras.ValidadorDespesa;
import br.com.condominio.financeiro.espelho.EspelhoOutboxService;
import br.com.condominio.financeiro.espelho.OperacaoEspelho;
import br.com.condominio.financeiro.fechamento.FechamentoRepository;
import br.com.condominio.financeiro.notificacao.NotificacaoAprovacaoService;
import br.com.condominio.financeiro.usuario.Acao;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtual;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Serviço de despesas (FIN-023). Calcula {@code valor_total}, gera {@code codigo} sequencial
 * ({@code D0001}…) e persiste os comprovantes no armazenamento privado. As regras de bloqueio
 * (B01–B11) e alerta (A01–A10) entram nas tasks FIN-024 a FIN-037.
 */
@Service
public class DespesaService {

  private final DespesaRepository despesas;
  private final ComprovanteRepository comprovantes;
  private final FornecedorRepository fornecedores;
  private final CategoriaRepository categorias;
  private final ContratoRepository contratos;
  private final ContaRepository contas;
  private final UsuarioRepository usuarios;
  private final ArmazenamentoArquivos armazenamento;
  private final UsuarioAtual usuarioAtual;
  private final VerificadorPerfil verificador;
  private final ValidadorDespesa validador;
  private final AlertaService alertaService;
  private final AlertaRepository alertaRepository;
  private final HistoricoEnvers historicoEnvers;
  private final NotificacaoAprovacaoService notificacaoAprovacao;
  private final EspelhoOutboxService espelhoOutbox;
  private final FechamentoRepository fechamentos;
  private final Clock clock;

  public DespesaService(
      DespesaRepository despesas,
      ComprovanteRepository comprovantes,
      FornecedorRepository fornecedores,
      CategoriaRepository categorias,
      ContratoRepository contratos,
      ContaRepository contas,
      UsuarioRepository usuarios,
      ArmazenamentoArquivos armazenamento,
      UsuarioAtual usuarioAtual,
      VerificadorPerfil verificador,
      ValidadorDespesa validador,
      AlertaService alertaService,
      AlertaRepository alertaRepository,
      HistoricoEnvers historicoEnvers,
      NotificacaoAprovacaoService notificacaoAprovacao,
      EspelhoOutboxService espelhoOutbox,
      FechamentoRepository fechamentos,
      Clock clock) {
    this.despesas = despesas;
    this.comprovantes = comprovantes;
    this.fornecedores = fornecedores;
    this.categorias = categorias;
    this.contratos = contratos;
    this.contas = contas;
    this.usuarios = usuarios;
    this.armazenamento = armazenamento;
    this.usuarioAtual = usuarioAtual;
    this.verificador = verificador;
    this.validador = validador;
    this.alertaService = alertaService;
    this.alertaRepository = alertaRepository;
    this.historicoEnvers = historicoEnvers;
    this.notificacaoAprovacao = notificacaoAprovacao;
    this.espelhoOutbox = espelhoOutbox;
    this.fechamentos = fechamentos;
    this.clock = clock;
  }

  /** Regra B02: total sempre calculado no serviço ({@code valor_liquido + iss + federal}). */
  public static BigDecimal calcularValorTotal(
      BigDecimal valorLiquido, BigDecimal issRetido, BigDecimal federalRetido) {
    BigDecimal liquido = valorLiquido == null ? BigDecimal.ZERO : valorLiquido;
    BigDecimal iss = issRetido == null ? BigDecimal.ZERO : issRetido;
    BigDecimal federal = federalRetido == null ? BigDecimal.ZERO : federalRetido;
    return liquido.add(iss).add(federal).setScale(2, RoundingMode.HALF_EVEN);
  }

  public static String formatarCodigo(long numero) {
    return String.format("D%04d", numero);
  }

  @Transactional(readOnly = true)
  public Despesa buscar(Long id) {
    verificador.exigirAcao(Acao.VISUALIZAR);
    return despesas
        .findById(id)
        .orElseThrow(() -> new RegistroNaoEncontradoException("Despesa não encontrada."));
  }

  /**
   * Lista paginada no banco, filtrada e ordenada, para todos os perfis (FIN-031, FIN-100). A
   * ordenação vem da lista branca {@link FiltroDespesas#ORDENACAO}.
   */
  @Transactional(readOnly = true)
  public Page<ItemListaDespesa> listar(FiltroDespesas filtro, ConsultaLista consulta) {
    verificador.exigirAcao(Acao.VISUALIZAR);
    Page<Despesa> resultado = consulta.executar(p -> despesas.findAll(especificacao(filtro), p));
    Pageable paginacao = resultado.getPageable();
    List<Despesa> conteudo = resultado.getContent();
    if (conteudo.isEmpty()) {
      return new PageImpl<>(List.of(), paginacao, resultado.getTotalElements());
    }
    List<Long> ids = conteudo.stream().map(Despesa::getId).toList();
    Map<Long, List<Alerta>> alertasPorDespesa = new LinkedHashMap<>();
    for (Alerta alerta : alertaRepository.findPorDespesas(ids)) {
      alertasPorDespesa
          .computeIfAbsent(alerta.getDespesa().getId(), k -> new ArrayList<>())
          .add(alerta);
    }
    List<ItemListaDespesa> itens =
        conteudo.stream()
            .map(d -> {
              List<Alerta> lista = alertasPorDespesa.getOrDefault(d.getId(), List.of());
              String resumo =
                  lista.isEmpty()
                      ? null
                      : lista.get(0).getRegra() + ": " + lista.get(0).getMensagem();
              return new ItemListaDespesa(d, lista.size(), resumo);
            })
            .toList();
    return new PageImpl<>(itens, paginacao, resultado.getTotalElements());
  }

  /**
   * Lista todas as despesas correspondentes ao filtro, sem paginação, para exportação CSV
   * (FIN-066).
   */
  @Transactional(readOnly = true)
  public List<Despesa> listarTodasFiltradas(FiltroDespesas filtro, ConsultaLista consulta) {
    verificador.exigirAcao(Acao.VER_RELATORIOS);
    return despesas.findAll(especificacao(filtro), consulta.sort());
  }

  @Transactional(readOnly = true)
  public FormularioDespesaAux.Opcoes opcoesFiltro() {
    verificador.exigirAcao(Acao.VISUALIZAR);
    return new FormularioDespesaAux.Opcoes(
        fornecedores.findAllByOrderByNomeAsc(),
        categorias.findAllByOrderByNomeAsc(),
        List.of(),
        List.of());
  }

  private static Specification<Despesa> especificacao(FiltroDespesas filtro) {
    return (root, query, cb) -> {
      List<Predicate> predicados = new ArrayList<>();
      LocalDate comp = filtro.competencia();
      if (comp != null) {
        predicados.add(cb.equal(root.get("competencia"), comp));
      }
      if (filtro.fornecedorId() != null) {
        predicados.add(cb.equal(root.get("fornecedor").get("id"), filtro.fornecedorId()));
      }
      if (filtro.categoriaId() != null) {
        predicados.add(cb.equal(root.get("categoria").get("id"), filtro.categoriaId()));
      }
      if (filtro.status() != null) {
        predicados.add(cb.equal(root.get("status"), filtro.status()));
      }
      if (filtro.origem() != null) {
        predicados.add(cb.equal(root.get("origemRecurso"), filtro.origem()));
      }
      if (filtro.comAlerta()) {
        Subquery<Long> sub = query.subquery(Long.class);
        Root<Alerta> alertaRoot = sub.from(Alerta.class);
        sub.select(cb.literal(1L)).where(cb.equal(alertaRoot.get("despesa"), root));
        predicados.add(cb.exists(sub));
      }
      Predicate busca =
          BuscaTexto.contem(
              cb,
              filtro.busca(),
              root.<String>get("codigo"),
              root.<String>get("descricao"),
              root.<String>get("nfNumero"),
              root.get("fornecedor").<String>get("nome"));
      if (busca != null) {
        predicados.add(busca);
      }
      return cb.and(predicados.toArray(new Predicate[0]));
    };
  }

  @Transactional(readOnly = true)
  public List<Comprovante> listarComprovantes(Long despesaId) {
    buscar(despesaId);
    return comprovantes.findByDespesaIdOrderByIdAsc(despesaId);
  }

  /** Carrega a ficha completa da despesa com comprovantes, alertas e histórico Envers (FIN-032). */
  @Transactional(readOnly = true)
  public FichaDespesa ficha(Long id) {
    Despesa despesa = buscar(id);
    if (despesa.getContrato() != null) {
      despesa.getContrato().getObjeto();
    }
    if (despesa.getConta() != null) {
      despesa.getConta().getNome();
    }
    if (despesa.getLancadoPor() != null) {
      despesa.getLancadoPor().getNome();
    }
    if (despesa.getEstornoDe() != null) {
      despesa.getEstornoDe().getCodigo();
    }
    List<Comprovante> listaComprovantes = comprovantes.findByDespesaIdOrderByIdAsc(id);
    List<Alerta> listaAlertas = alertaService.listarPorDespesa(id);
    List<HistoricoDespesa> historico =
        historicoEnvers.listar(Despesa.class, id).stream().map(HistoricoDespesa::de).toList();
    return new FichaDespesa(despesa, listaComprovantes, listaAlertas, historico);
  }

  /** Carrega um comprovante interno do armazenamento privado (FIN-018/FIN-032). */
  @Transactional(readOnly = true)
  public ConteudoComprovante buscarComprovanteParaDownload(Long comprovanteId) {
    verificador.exigirAcao(Acao.VISUALIZAR);
    Comprovante comprovante =
        comprovantes
            .findById(comprovanteId)
            .orElseThrow(() -> new RegistroNaoEncontradoException("Comprovante não encontrado."));
    if (comprovante.getArquivoChave() == null || comprovante.getArquivoChave().isBlank()) {
      throw new RegistroNaoEncontradoException(
          "Este comprovante possui apenas link externo e não tem arquivo armazenado.");
    }
    byte[] bytes = armazenamento.abrir(comprovante.getArquivoChave());
    return new ConteudoComprovante(comprovante, bytes);
  }

  @Transactional(readOnly = true)
  public FormularioDespesaAux.Opcoes opcoesFormulario(Long fornecedorId) {
    verificador.exigirAcao(Acao.LANCAR_DESPESA);
    List<Contrato> listaContratos =
        fornecedorId == null
            ? contratos.findBySituacaoOrderByObjetoAsc(SituacaoContrato.VIGENTE)
            : contratos.findByFornecedorIdAndSituacaoOrderByObjetoAsc(
                fornecedorId, SituacaoContrato.VIGENTE);
    return new FormularioDespesaAux.Opcoes(
        fornecedores.findAllByOrderByNomeAsc(),
        categorias.findAllByOrderByNomeAsc(),
        listaContratos,
        contas.findAllByOrderByNomeAsc());
  }

  @Transactional(readOnly = true)
  public List<Fornecedor> buscarFornecedoresParaLancamento(String trecho) {
    verificador.exigirAcao(Acao.LANCAR_DESPESA);
    if (trecho == null || trecho.isBlank()) {
      return fornecedores.findAllByOrderByNomeAsc();
    }
    return fornecedores.findByNomeContainingIgnoreCaseOrderByNomeAsc(trecho.trim());
  }

  @Transactional(readOnly = true)
  public FormularioDespesaAux.SugestaoFornecedor sugestaoFornecedor(Long fornecedorId) {
    verificador.exigirAcao(Acao.LANCAR_DESPESA);
    if (fornecedorId == null) {
      return new FormularioDespesaAux.SugestaoFornecedor(
          null, contratos.findBySituacaoOrderByObjetoAsc(SituacaoContrato.VIGENTE));
    }
    Fornecedor f = fornecedor(fornecedorId);
    Long catId = f.getCategoriaPadrao() == null ? null : f.getCategoriaPadrao().getId();
    List<Contrato> vigentes =
        contratos.findByFornecedorIdAndSituacaoOrderByObjetoAsc(
            fornecedorId, SituacaoContrato.VIGENTE);
    return new FormularioDespesaAux.SugestaoFornecedor(catId, vigentes);
  }

  @Transactional(readOnly = true)
  public FormularioDespesaAux.SugestaoContrato sugestaoContrato(Long contratoId) {
    verificador.exigirAcao(Acao.LANCAR_DESPESA);
    if (contratoId == null) {
      return new FormularioDespesaAux.SugestaoContrato(null, 1, 1, null);
    }
    Contrato c = contratoOpcional(contratoId);
    int total = c.getParcelasTotais() == null ? 1 : c.getParcelasTotais();
    int proxima = 1;
    if (c.getParcelasTotais() != null) {
      Integer maior =
          despesas.findMaiorParcelaPaga(
              c.getId(),
              List.of(
                  StatusDespesa.LANCADA,
                  StatusDespesa.APROVADA,
                  StatusDespesa.PAGA,
                  StatusDespesa.CONCILIADA,
                  StatusDespesa.MIGRADA));
      if (maior != null) {
        proxima = Math.min(maior + 1, total);
      }
    }
    return new FormularioDespesaAux.SugestaoContrato(
        c.getCategoria().getId(), proxima, total, c.getValorMensalReferencia());
  }

  @Transactional
  public Despesa lancar(DespesaDados dados) {
    return salvarNova(dados, StatusDespesa.LANCADA);
  }

  @Transactional
  public Despesa salvarRascunho(DespesaDados dados) {
    return salvarNova(dados, StatusDespesa.RASCUNHO);
  }

  /**
   * Gera uma despesa de tarifa bancária diretamente a partir de uma saída do extrato já conciliada
   * (FIN-054). Passa pelo validador com {@code geradaPeloExtrato = true}, aplicando a exceção
   * documentada à regra B08 (o comprovante é o próprio extrato) e preservando todas as demais
   * regras.
   */
  @Transactional
  public Despesa lancarTarifaDeExtrato(
      Fornecedor fornecedor,
      Categoria categoria,
      Conta conta,
      LocalDate data,
      BigDecimal valor,
      String descricao) {
    verificador.exigirAcao(Acao.CONCILIAR);
    DespesaDados dados =
        new DespesaDados(
            fornecedor.getId(),
            categoria.getId(),
            null,
            descricao,
            data.withDayOfMonth(1),
            null,
            null,
            1,
            1,
            data,
            data,
            FormaPagamento.DEBITO_AUTOMATICO,
            conta.getId(),
            OrigemRecurso.SALDO_EM_CONTA,
            valor,
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            TipoGasto.FIXO,
            null,
            List.of());
    BigDecimal valorTotal = calcularValorTotal(valor, BigDecimal.ZERO, BigDecimal.ZERO);
    LocalDate dataLancamento = LocalDate.now(clock);
    validador.validar(
        ContextoDespesa.paraTarifaExtrato(
            dataLancamento, fornecedor, categoria, conta, dados, valorTotal));

    String codigo = formatarCodigo(despesas.proximoNumeroCodigo());
    Despesa salva =
        despesas.save(
            Despesa.nova(
                codigo,
                dataLancamento,
                usuarioLancador(),
                fornecedor,
                categoria,
                null,
                conta,
                dados,
                valorTotal,
                StatusDespesa.CONCILIADA));
    alertaService.avaliar(salva);
    espelhoOutbox.enfileirarDespesa(salva, OperacaoEspelho.CRIAR, List.of());
    return salva;
  }

  @Transactional
  public Despesa alterar(Long id, DespesaDados dados) {
    verificador.exigirAcao(Acao.LANCAR_DESPESA);
    Despesa existente = buscar(id);
    Fornecedor fornecedor = fornecedor(dados.fornecedorId());
    Categoria categoria = categoria(dados.categoriaId());
    Contrato contrato = contratoOpcional(dados.contratoId());
    Conta conta = contaOpcional(dados.contaId());

    BigDecimal valorTotal =
        calcularValorTotal(dados.valorLiquido(), dados.issRetido(), dados.federalRetido());

    List<TipoComprovante> tipos = new ArrayList<>();
    for (Comprovante atual : comprovantes.findByDespesaIdOrderByIdAsc(id)) {
      tipos.add(atual.getTipo());
    }
    if (dados.comprovantes() != null) {
      for (AnexoComprovante anexo : dados.comprovantes()) {
        if (anexo.tipo() != null) {
          tipos.add(anexo.tipo());
        }
      }
    }

    validador.validar(
        ContextoDespesa.paraEdicao(
            existente,
            fornecedor,
            categoria,
            contrato,
            conta,
            dados,
            valorTotal,
            existente.getStatus(),
            tipos));

    existente.alterar(fornecedor, categoria, contrato, conta, dados, valorTotal);
    if (dados.comprovantes() != null) {
      for (AnexoComprovante anexo : dados.comprovantes()) {
        salvarComprovante(existente, anexo);
      }
    }
    if (existente.getStatus() != StatusDespesa.RASCUNHO) {
      alertaService.avaliar(existente);
    }
    if (existente.getStatus() == StatusDespesa.PAGA) {
      espelhoOutbox.enfileirarDespesaSeAplicavel(
          existente, OperacaoEspelho.ATUALIZAR, linksComprovantesAtuais(existente.getId()));
    }
    return existente;
  }

  /**
   * Cancela uma despesa com status LANCADA ou RECUSADA exigindo motivo obrigatório (FIN-033).
   * Registros de negócio nunca são apagados: a despesa permanece auditável com status CANCELADA.
   */
  @Transactional
  public Despesa cancelar(Long id, String motivo) {
    verificador.exigirAcao(Acao.CANCELAR_DESPESA);
    if (motivo == null || motivo.isBlank()) {
      throw new CampoInvalidoException("motivo", "Informe o motivo do cancelamento.");
    }
    Despesa despesa = buscar(id);
    if (fechamentos.existsByMes(despesa.getCompetencia().withDayOfMonth(1))) {
      throw new CampoInvalidoException(
          "competencia", "Não é possível cancelar despesa de um mês já fechado (regra B09).");
    }
    if (despesa.getStatus() != StatusDespesa.LANCADA
        && despesa.getStatus() != StatusDespesa.RECUSADA) {
      throw new CampoInvalidoException(
          "status", "Só é possível cancelar despesas com status Lançada ou Recusada.");
    }
    despesa.cancelar(motivo);
    return despesa;
  }

  /**
   * Estorna uma despesa paga/conciliada/migrada de um mês fechado criando uma despesa negativa
   * ligada ({@code estorno_de}) no mês aberto, seguindo o fluxo normal de aprovação (FIN-058). O
   * mês fechado não é alterado.
   */
  @Transactional
  public Despesa estornar(Long despesaOriginalId, LocalDate competenciaAberta, String motivo) {
    verificador.exigirAcao(Acao.LANCAR_DESPESA);
    if (motivo == null || motivo.isBlank()) {
      throw new CampoInvalidoException("motivo", "Informe o motivo do estorno.");
    }
    if (competenciaAberta == null) {
      throw new CampoInvalidoException(
          "competencia", "Informe a competência aberta para o estorno.");
    }
    LocalDate compDestino = competenciaAberta.withDayOfMonth(1);
    if (fechamentos.existsByMes(compDestino)) {
      throw new CampoInvalidoException(
          "competencia", "O estorno precisa ser lançado em um mês aberto (regra B09).");
    }
    Despesa original = buscar(despesaOriginalId);
    if (original.isEstorno()) {
      throw new CampoInvalidoException("despesaId", "Não é possível estornar um estorno.");
    }
    if (!fechamentos.existsByMes(original.getCompetencia().withDayOfMonth(1))) {
      throw new CampoInvalidoException(
          "despesaId",
          "O mês desta despesa ainda está aberto; altere ou cancele diretamente em vez de estornar.");
    }
    if (original.getStatus() != StatusDespesa.PAGA
        && original.getStatus() != StatusDespesa.CONCILIADA
        && original.getStatus() != StatusDespesa.MIGRADA) {
      throw new CampoInvalidoException(
          "status", "Somente despesas pagas, conciliadas ou migradas podem ser estornadas.");
    }
    if (despesas.existsByEstornoDeIdAndStatusNotIn(
        original.getId(), List.of(StatusDespesa.CANCELADA, StatusDespesa.RECUSADA))) {
      throw new CampoInvalidoException("despesaId", "Esta despesa já possui um estorno ativo.");
    }

    String codigo = formatarCodigo(despesas.proximoNumeroCodigo());
    Despesa estorno =
        despesas.save(
            Despesa.estorno(
                codigo, LocalDate.now(clock), usuarioLancador(), original, compDestino, motivo));
    alertaService.avaliar(estorno);
    notificacaoAprovacao.notificarDespesaLancada(estorno);
    return estorno;
  }

  /** Lista despesas aprovadas aguardando pagamento, ordenadas por vencimento (FIN-043). */
  @Transactional(readOnly = true)
  public Page<Despesa> pesquisarAPagar(FiltroAPagar filtro, ConsultaLista consulta) {
    verificador.exigirAcao(Acao.MARCAR_DESPESA_PAGA);
    LocalDate hoje = LocalDate.now(clock);
    Specification<Despesa> spec =
        (root, query, cb) -> {
          List<Predicate> predicados = new ArrayList<>();
          predicados.add(cb.equal(root.get("status"), StatusDespesa.APROVADA));
          if (filtro.categoriaId() != null) {
            predicados.add(cb.equal(root.get("categoria").get("id"), filtro.categoriaId()));
          }
          if (filtro.apenasVencidas()) {
            predicados.add(cb.lessThan(root.get("vencimento"), hoje));
          }
          Predicate busca =
              BuscaTexto.contem(
                  cb,
                  filtro.busca(),
                  root.<String>get("codigo"),
                  root.<String>get("descricao"),
                  root.<String>get("nfNumero"),
                  root.get("fornecedor").<String>get("nome"));
          if (busca != null) {
            predicados.add(busca);
          }
          return cb.and(predicados.toArray(new Predicate[0]));
        };
    return consulta.executar(p -> despesas.findAll(spec, p));
  }

  @Transactional(readOnly = true)
  public List<Despesa> listarAPagar() {
    verificador.exigirAcao(Acao.MARCAR_DESPESA_PAGA);
    return despesas.findAprovadasParaPagamento();
  }

  @Transactional(readOnly = true)
  public List<Conta> listarContasParaPagamento() {
    verificador.exigirAcao(Acao.MARCAR_DESPESA_PAGA);
    return contas.findAllByOrderByNomeAsc();
  }

  /**
   * Marca uma despesa {@code APROVADA} como {@code PAGA} atualizando apenas os campos permitidos
   * pela regra B10 ({@code data_pagamento}, {@code conta} e comprovante de pagamento opcional;
   * FIN-043).
   */
  @Transactional
  public Despesa marcarComoPaga(
      Long id, LocalDate dataPagamento, Long contaId, ArquivoEnviado comprovantePagamento) {
    verificador.exigirAcao(Acao.MARCAR_DESPESA_PAGA);
    if (dataPagamento == null) {
      throw new CampoInvalidoException("dataPagamento", "Informe a data do pagamento.");
    }
    if (contaId == null) {
      throw new CampoInvalidoException("contaId", "Escolha a conta usada no pagamento.");
    }

    Despesa despesa =
        despesas
            .findByIdComLock(id)
            .orElseThrow(() -> new RegistroNaoEncontradoException("Despesa não encontrada."));
    if (despesa.getStatus() != StatusDespesa.APROVADA) {
      throw new CampoInvalidoException(
          "status", "Só é possível marcar como paga uma despesa aprovada.");
    }

    Conta conta =
        contas
            .findById(contaId)
            .orElseThrow(() -> new CampoInvalidoException("contaId", "Conta não encontrada."));

    List<TipoComprovante> tipos = new ArrayList<>();
    for (Comprovante atual : comprovantes.findByDespesaIdOrderByIdAsc(id)) {
      tipos.add(atual.getTipo());
    }
    boolean temNovoComprovante =
        comprovantePagamento != null
            && comprovantePagamento.conteudo() != null
            && comprovantePagamento.conteudo().length > 0;
    if (temNovoComprovante) {
      tipos.add(TipoComprovante.COMPROVANTE_PAGAMENTO);
    }

    DespesaDados dadosPagamento =
        new DespesaDados(
            despesa.getFornecedor().getId(),
            despesa.getCategoria().getId(),
            despesa.getContrato() == null ? null : despesa.getContrato().getId(),
            despesa.getDescricao(),
            despesa.getCompetencia(),
            despesa.getNfNumero(),
            despesa.getNfData(),
            despesa.getParcela(),
            despesa.getTotalParcelas(),
            despesa.getVencimento(),
            dataPagamento,
            despesa.getFormaPagamento(),
            conta.getId(),
            despesa.getOrigemRecurso(),
            despesa.getValorLiquido(),
            despesa.getIssRetido(),
            despesa.getFederalRetido(),
            despesa.getTipoGasto(),
            despesa.getJustificativaValor(),
            List.of());

    validador.validar(
        ContextoDespesa.paraEdicao(
            despesa,
            despesa.getFornecedor(),
            despesa.getCategoria(),
            despesa.getContrato(),
            conta,
            dadosPagamento,
            despesa.getValorTotal(),
            despesa.getStatus(),
            tipos));

    despesa.marcarPaga(dataPagamento, conta);
    if (temNovoComprovante) {
      salvarComprovante(
          despesa,
          new AnexoComprovante(TipoComprovante.COMPROVANTE_PAGAMENTO, comprovantePagamento, null));
    }
    alertaService.avaliar(despesa);
    espelhoOutbox.enfileirarDespesaSeAplicavel(
        despesa, OperacaoEspelho.CRIAR, linksComprovantesAtuais(despesa.getId()));
    return despesa;
  }

  /**
   * Anexa um comprovante de pagamento depois da aprovação ou do pagamento (permitido por B10). Se a
   * despesa já estiver {@code PAGA}, gera evento {@code ATUALIZAR} para atualizar a coluna P na
   * planilha (FIN-084).
   */
  @Transactional
  public Comprovante anexarComprovantePagamento(Long despesaId, ArquivoEnviado arquivo) {
    verificador.exigirAcao(Acao.MARCAR_DESPESA_PAGA);
    if (arquivo == null || arquivo.conteudo() == null || arquivo.conteudo().length == 0) {
      throw new CampoInvalidoException("comprovante", "Escolha o arquivo do comprovante.");
    }
    Despesa despesa =
        despesas
            .findByIdComLock(despesaId)
            .orElseThrow(() -> new RegistroNaoEncontradoException("Despesa não encontrada."));
    if (fechamentos.existsByMes(despesa.getCompetencia().withDayOfMonth(1))) {
      throw new CampoInvalidoException(
          "competencia",
          "Não é possível alterar comprovantes de despesa de um mês já fechado (regra B09).");
    }
    if (despesa.getStatus() != StatusDespesa.APROVADA
        && despesa.getStatus() != StatusDespesa.PAGA) {
      throw new CampoInvalidoException(
          "status", "Comprovante de pagamento só pode ser anexado em despesas aprovadas ou pagas.");
    }
    Comprovante salvo =
        salvarComprovante(
            despesa, new AnexoComprovante(TipoComprovante.COMPROVANTE_PAGAMENTO, arquivo, null));
    alertaService.avaliar(despesa);
    if (despesa.getStatus() == StatusDespesa.PAGA) {
      espelhoOutbox.enfileirarDespesaSeAplicavel(
          despesa, OperacaoEspelho.ATUALIZAR, linksComprovantesAtuais(despesa.getId()));
    }
    return salvo;
  }

  private List<String> linksComprovantesAtuais(Long despesaId) {
    List<String> links = new ArrayList<>();
    for (Comprovante c : comprovantes.findByDespesaIdOrderByIdAsc(despesaId)) {
      if (c.getUrlDriveEspelho() != null && !c.getUrlDriveEspelho().isBlank()) {
        links.add(c.getUrlDriveEspelho());
      } else if (c.getUrlExterna() != null && !c.getUrlExterna().isBlank()) {
        links.add(c.getUrlExterna());
      }
    }
    return links;
  }

  private Despesa salvarNova(DespesaDados dados, StatusDespesa status) {
    verificador.exigirAcao(Acao.LANCAR_DESPESA);
    Fornecedor fornecedor = fornecedor(dados.fornecedorId());
    Categoria categoria = categoria(dados.categoriaId());
    Contrato contrato = contratoOpcional(dados.contratoId());
    Conta conta = contaOpcional(dados.contaId());
    Usuario lancador = usuarioLancador();

    LocalDate dataLancamento = LocalDate.now(clock);
    BigDecimal valorTotal =
        calcularValorTotal(dados.valorLiquido(), dados.issRetido(), dados.federalRetido());

    if (status == StatusDespesa.LANCADA) {
      List<TipoComprovante> tiposComprovante =
          dados.comprovantes() == null
              ? List.of()
              : dados.comprovantes().stream()
                  .filter(a -> a.tipo() != null)
                  .map(AnexoComprovante::tipo)
                  .toList();
      validador.validar(
          ContextoDespesa.paraNova(
              dataLancamento,
              fornecedor,
              categoria,
              contrato,
              conta,
              dados,
              valorTotal,
              status,
              tiposComprovante));
    }

    String codigo = formatarCodigo(despesas.proximoNumeroCodigo());

    Despesa salva =
        despesas.save(
            Despesa.nova(
                codigo,
                dataLancamento,
                lancador,
                fornecedor,
                categoria,
                contrato,
                conta,
                dados,
                valorTotal,
                status));

    if (dados.comprovantes() != null) {
      for (AnexoComprovante anexo : dados.comprovantes()) {
        salvarComprovante(salva, anexo);
      }
    }
    if (status == StatusDespesa.LANCADA) {
      alertaService.avaliar(salva);
      notificacaoAprovacao.notificarDespesaLancada(salva);
    }
    return salva;
  }

  private Comprovante salvarComprovante(Despesa despesa, AnexoComprovante anexo) {
    if (anexo.tipo() == null) {
      throw new CampoInvalidoException("comprovantes", "Informe o tipo do comprovante.");
    }
    if (anexo.arquivo() != null
        && anexo.arquivo().conteudo() != null
        && anexo.arquivo().conteudo().length > 0) {
      ArquivoArmazenado guardado;
      try {
        guardado = armazenamento.salvar(anexo.arquivo());
      } catch (ArquivoInvalidoException e) {
        throw new CampoInvalidoException("comprovantes", e.getMessage());
      }
      return comprovantes.save(Comprovante.deArquivo(despesa, anexo.tipo(), guardado));
    }
    if (anexo.urlExterna() != null && !anexo.urlExterna().isBlank()) {
      return comprovantes.save(Comprovante.deUrlExterna(despesa, anexo.tipo(), anexo.urlExterna()));
    }
    throw new CampoInvalidoException(
        "comprovantes", "Envie um arquivo ou informe o link externo do comprovante.");
  }

  private Fornecedor fornecedor(Long id) {
    if (id == null) {
      throw new CampoInvalidoException("fornecedorId", "Escolha um fornecedor.");
    }
    return fornecedores
        .findById(id)
        .orElseThrow(() -> new CampoInvalidoException("fornecedorId", "Escolha um fornecedor."));
  }

  private Categoria categoria(Long id) {
    if (id == null) {
      throw new CampoInvalidoException("categoriaId", "Escolha uma categoria.");
    }
    return categorias
        .findById(id)
        .orElseThrow(() -> new CampoInvalidoException("categoriaId", "Escolha uma categoria."));
  }

  private Contrato contratoOpcional(Long id) {
    if (id == null) {
      return null;
    }
    return contratos
        .findById(id)
        .orElseThrow(() -> new CampoInvalidoException("contratoId", "Contrato não encontrado."));
  }

  private Conta contaOpcional(Long id) {
    if (id == null) {
      return null;
    }
    return contas
        .findById(id)
        .orElseThrow(() -> new CampoInvalidoException("contaId", "Conta não encontrada."));
  }

  private Usuario usuarioLancador() {
    Usuario atual = usuarioAtual.obter();
    if (atual.getId() != null) {
      return usuarios.getReferenceById(atual.getId());
    }
    return usuarios.findByEmail(atual.getEmail()).orElse(null);
  }
}
