package br.com.condominio.financeiro.extrato;

import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.categoria.CategoriaRepository;
import br.com.condominio.financeiro.cadastro.conta.Conta;
import br.com.condominio.financeiro.cadastro.conta.ContaRepository;
import br.com.condominio.financeiro.cadastro.fornecedor.Fornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorRepository;
import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.comum.RegistroNaoEncontradoException;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaRepository;
import br.com.condominio.financeiro.despesa.DespesaService;
import br.com.condominio.financeiro.entrada.Entrada;
import br.com.condominio.financeiro.entrada.EntradaRepository;
import br.com.condominio.financeiro.entrada.TransferenciaInterna;
import br.com.condominio.financeiro.entrada.TransferenciaInternaRepository;
import br.com.condominio.financeiro.fechamento.FechamentoRepository;
import br.com.condominio.financeiro.notificacao.NotificacaoExtratoService;
import br.com.condominio.financeiro.usuario.Acao;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtual;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Conciliação automática e manual de lançamentos de extrato bancário com despesas, entradas e
 * transferências internas (FIN-051, FIN-052). Tolerância automática: mesma conta, diferença de
 * valor menor que R$ 0,01 e data a até 3 dias.
 */
@Service
public class ConciliacaoService {

  public static final int TOLERANCIA_DIAS = 3;
  public static final String CATEGORIA_TARIFAS_BANCARIAS = "Tarifas bancárias";
  private static final BigDecimal TOLERANCIA_VALOR = new BigDecimal("0.01");

  private final LancamentoExtratoRepository lancamentos;
  private final ImportacaoExtratoRepository importacoes;
  private final ContaRepository contas;
  private final DespesaRepository despesas;
  private final DespesaService despesaService;
  private final CategoriaRepository categorias;
  private final FornecedorRepository fornecedores;
  private final EntradaRepository entradas;
  private final TransferenciaInternaRepository transferencias;
  private final UsuarioRepository usuarios;
  private final UsuarioAtual usuarioAtual;
  private final VerificadorPerfil verificador;
  private final NotificacaoExtratoService notificacaoExtrato;
  private final TarifaExtratoProperties tarifaProperties;
  private final FechamentoRepository fechamentos;

  public ConciliacaoService(
      LancamentoExtratoRepository lancamentos,
      ImportacaoExtratoRepository importacoes,
      ContaRepository contas,
      DespesaRepository despesas,
      DespesaService despesaService,
      CategoriaRepository categorias,
      FornecedorRepository fornecedores,
      EntradaRepository entradas,
      TransferenciaInternaRepository transferencias,
      UsuarioRepository usuarios,
      UsuarioAtual usuarioAtual,
      VerificadorPerfil verificador,
      NotificacaoExtratoService notificacaoExtrato,
      TarifaExtratoProperties tarifaProperties,
      FechamentoRepository fechamentos) {
    this.lancamentos = lancamentos;
    this.importacoes = importacoes;
    this.contas = contas;
    this.despesas = despesas;
    this.despesaService = despesaService;
    this.categorias = categorias;
    this.fornecedores = fornecedores;
    this.entradas = entradas;
    this.transferencias = transferencias;
    this.usuarios = usuarios;
    this.usuarioAtual = usuarioAtual;
    this.verificador = verificador;
    this.notificacaoExtrato = notificacaoExtrato;
    this.tarifaProperties = tarifaProperties;
    this.fechamentos = fechamentos;
  }

  @Transactional
  public ResumoConciliacao conciliarAutomaticamente(Long contaIdOpcional) {
    verificador.exigirAcao(Acao.CONCILIAR);
    Usuario autor = usuarioConciliador();

    List<LancamentoExtrato> pendentes =
        lancamentos.findParaConciliar(
            List.of(
                StatusConciliacao.PENDENTE,
                StatusConciliacao.AMBIGUO,
                StatusConciliacao.SEM_CORRESPONDENTE),
            contaIdOpcional);

    Set<Long> despesasUsadas = new HashSet<>();
    Set<Long> entradasUsadas = new HashSet<>();
    Set<String> transferenciasUsadas = new HashSet<>();

    int conciliados = 0;
    int ambiguos = 0;
    List<LancamentoExtrato> semCorrespondente = new ArrayList<>();
    List<LancamentoExtrato> novasSaidasSemCorrespondente = new ArrayList<>();

    for (LancamentoExtrato lancamento : pendentes) {
      if (fechamentos.existsByMes(lancamento.getData().withDayOfMonth(1))) {
        continue;
      }
      StatusConciliacao statusAnterior = lancamento.getStatusConciliacao();
      StatusConciliacao resultado =
          lancamento.isSaida()
              ? conciliarSaida(lancamento, autor, despesasUsadas, transferenciasUsadas)
              : conciliarEntrada(lancamento, autor, entradasUsadas, transferenciasUsadas);
      switch (resultado) {
        case CONCILIADO -> conciliados++;
        case AMBIGUO -> ambiguos++;
        case SEM_CORRESPONDENTE -> {
          semCorrespondente.add(lancamento);
          if (lancamento.isSaida() && statusAnterior != StatusConciliacao.SEM_CORRESPONDENTE) {
            novasSaidasSemCorrespondente.add(lancamento);
          }
        }
        default -> {
          // não ocorre no fluxo automático
        }
      }
    }
    notificacaoExtrato.notificarSaidasSemCorrespondente(novasSaidasSemCorrespondente);
    return new ResumoConciliacao(
        conciliados, ambiguos, semCorrespondente.size(), List.copyOf(semCorrespondente));
  }

  /** Monta o painel completo da tela de conciliação (FIN-052). */
  @Transactional(readOnly = true)
  public PainelConciliacao painel(Long contaIdOpcional) {
    verificador.exigirAcao(Acao.CONCILIAR);
    List<Conta> todasContas = contas.findAllByOrderByNomeAsc();
    ImportacaoExtrato ultima =
        importacoes.findTodasRecentes().stream()
            .filter(i -> contaIdOpcional == null || i.getConta().getId().equals(contaIdOpcional))
            .findFirst()
            .orElse(null);

    List<LancamentoExtrato> todos = lancamentos.findDetalhados(contaIdOpcional);
    List<LancamentoExtrato> pendentes = new ArrayList<>();
    List<LancamentoExtrato> semLancamento = new ArrayList<>();
    List<ItemAmbiguo> ambiguos = new ArrayList<>();
    List<LancamentoExtrato> conciliados = new ArrayList<>();
    List<LancamentoExtrato> ignorados = new ArrayList<>();

    for (LancamentoExtrato l : todos) {
      switch (l.getStatusConciliacao()) {
        case PENDENTE -> pendentes.add(l);
        case SEM_CORRESPONDENTE -> semLancamento.add(l);
        case AMBIGUO ->
            ambiguos.add(new ItemAmbiguo(l, candidatasDespesa(l), candidatasEntrada(l)));
        case CONCILIADO -> conciliados.add(l);
        case IGNORADO -> ignorados.add(l);
      }
    }

    List<Despesa> despDisponiveis =
        despesas.findParaConciliacaoManual(contaIdOpcional).stream()
            .filter(d -> !lancamentos.existsByDespesaId(d.getId()))
            .toList();
    List<Entrada> entDisponiveis =
        entradas.findParaConciliacaoManual(contaIdOpcional).stream()
            .filter(e -> !lancamentos.existsByEntradaId(e.getId()))
            .toList();
    List<TransferenciaInterna> transfDisponiveis =
        transferencias.findTodasDetalhadas().stream()
            .filter(t ->
                contaIdOpcional == null
                    || t.getContaOrigem().getId().equals(contaIdOpcional)
                    || t.getContaDestino().getId().equals(contaIdOpcional))
            .toList();

    Set<Long> tarifasIds = new HashSet<>();
    for (LancamentoExtrato l : semLancamento) {
      if (ehTarifaBancaria(l)) {
        tarifasIds.add(l.getId());
      }
    }

    return new PainelConciliacao(
        todasContas,
        contaIdOpcional,
        ultima,
        pendentes,
        semLancamento,
        ambiguos,
        conciliados,
        ignorados,
        despDisponiveis,
        entDisponiveis,
        transfDisponiveis,
        Set.copyOf(tarifasIds));
  }

  public boolean ehTarifaBancaria(LancamentoExtrato lancamento) {
    return lancamento != null
        && lancamento.isSaida()
        && tarifaProperties.corresponde(lancamento.getMemo());
  }

  /**
   * Gera despesa na categoria {@code Tarifas bancárias} já conciliada a partir de uma saída do
   * extrato cujo memo corresponde aos termos configurados, dispensando comprovante (exceção à B08;
   * FIN-054).
   */
  @Transactional
  public Despesa gerarDespesaTarifa(Long lancamentoId) {
    verificador.exigirAcao(Acao.CONCILIAR);
    LancamentoExtrato lancamento = buscarLancamento(lancamentoId);
    if (lancamento.getStatusConciliacao() == StatusConciliacao.CONCILIADO) {
      throw new CampoInvalidoException("lancamentoId", "Este lançamento já está conciliado.");
    }
    if (!ehTarifaBancaria(lancamento)) {
      throw new CampoInvalidoException(
          "lancamentoId",
          "Este lançamento não corresponde aos termos configurados de tarifa bancária.");
    }
    Categoria categoriaTarifa =
        categorias
            .findByNomeIgnoreCase(CATEGORIA_TARIFAS_BANCARIAS)
            .orElseThrow(() ->
                new CampoInvalidoException(
                    "categoria",
                    "Cadastre a categoria \"Tarifas bancárias\" antes de gerar tarifas pelo extrato."));
    Fornecedor fornecedorBanco = resolverFornecedorBanco(lancamento.getConta(), categoriaTarifa);

    Despesa despesa =
        despesaService.lancarTarifaDeExtrato(
            fornecedorBanco,
            categoriaTarifa,
            lancamento.getConta(),
            lancamento.getData(),
            lancamento.valorAbsoluto(),
            lancamento.getMemo());
    lancamento.conciliarComDespesa(
        despesa,
        MetodoConciliacao.MANUAL,
        usuarioConciliador(),
        "Tarifa bancária gerada a partir do extrato");
    return despesa;
  }

  private Fornecedor resolverFornecedorBanco(Conta conta, Categoria categoriaTarifa) {
    if (conta.getBanco() != null && !conta.getBanco().isBlank()) {
      List<Fornecedor> porBanco =
          fornecedores.findByNomeContainingIgnoreCaseOrderByNomeAsc(conta.getBanco().trim());
      if (!porBanco.isEmpty()) {
        return porBanco.get(0);
      }
    }
    return fornecedores.findAllByOrderByNomeAsc().stream()
        .filter(f ->
            f.getCategoriaPadrao() != null
                && f.getCategoriaPadrao().getId().equals(categoriaTarifa.getId()))
        .findFirst()
        .orElseThrow(() ->
            new CampoInvalidoException(
                "fornecedor",
                "Cadastre um fornecedor para o banco "
                    + conta.getBanco()
                    + " antes de gerar tarifas pelo extrato."));
  }

  /**
   * Vincula manualmente uma saída do extrato a uma despesa, gravando método MANUAL, autor e motivo.
   */
  @Transactional
  public LancamentoExtrato vincularDespesaManual(Long lancamentoId, Long despesaId, String motivo) {
    verificador.exigirAcao(Acao.CONCILIAR);
    String motivoLimpo = exigirMotivo(motivo);
    LancamentoExtrato lancamento = buscarLancamento(lancamentoId);
    if (!lancamento.isSaida()) {
      throw new CampoInvalidoException(
          "despesaId", "Somente saídas do extrato podem ser vinculadas a uma despesa.");
    }
    Despesa despesa =
        despesas
            .findById(despesaId)
            .orElseThrow(() -> new CampoInvalidoException("despesaId", "Despesa não encontrada."));
    if (lancamentos.existsByDespesaId(despesa.getId())) {
      throw new CampoInvalidoException(
          "despesaId", "Esta despesa já está vinculada a outro lançamento do extrato.");
    }
    lancamento.conciliarComDespesa(
        despesa, MetodoConciliacao.MANUAL, usuarioConciliador(), motivoLimpo);
    despesa.marcarConciliada();
    return lancamento;
  }

  /**
   * Vincula manualmente um crédito do extrato a uma entrada, gravando método MANUAL, autor e
   * motivo.
   */
  @Transactional
  public LancamentoExtrato vincularEntradaManual(Long lancamentoId, Long entradaId, String motivo) {
    verificador.exigirAcao(Acao.CONCILIAR);
    String motivoLimpo = exigirMotivo(motivo);
    LancamentoExtrato lancamento = buscarLancamento(lancamentoId);
    if (!lancamento.isEntrada()) {
      throw new CampoInvalidoException(
          "entradaId", "Somente créditos do extrato podem ser vinculados a uma entrada.");
    }
    Entrada entrada =
        entradas
            .findById(entradaId)
            .orElseThrow(() -> new CampoInvalidoException("entradaId", "Entrada não encontrada."));
    if (lancamentos.existsByEntradaId(entrada.getId())) {
      throw new CampoInvalidoException(
          "entradaId", "Esta entrada já está vinculada a outro lançamento do extrato.");
    }
    lancamento.conciliarComEntrada(
        entrada, MetodoConciliacao.MANUAL, usuarioConciliador(), motivoLimpo);
    entrada.marcarConciliada();
    return lancamento;
  }

  /** Vincula manualmente um lançamento do extrato a uma transferência interna com motivo. */
  @Transactional
  public LancamentoExtrato vincularTransferenciaManual(
      Long lancamentoId, Long transferenciaId, String motivo) {
    verificador.exigirAcao(Acao.CONCILIAR);
    String motivoLimpo = exigirMotivo(motivo);
    LancamentoExtrato lancamento = buscarLancamento(lancamentoId);
    TransferenciaInterna transferencia =
        transferencias
            .findById(transferenciaId)
            .orElseThrow(() ->
                new CampoInvalidoException("transferenciaId", "Transferência não encontrada."));
    Long contaId = lancamento.getConta().getId();
    if (lancamentos.existsByTransferenciaIdAndContaId(transferencia.getId(), contaId)) {
      throw new CampoInvalidoException(
          "transferenciaId", "Esta transferência já está conciliada nesta conta.");
    }
    lancamento.conciliarComTransferencia(
        transferencia, MetodoConciliacao.MANUAL, usuarioConciliador(), motivoLimpo);
    transferencia.marcarConciliada();
    return lancamento;
  }

  /** Marca manualmente um lançamento do extrato como ignorado, registrando autor e motivo. */
  @Transactional
  public LancamentoExtrato ignorarManual(Long lancamentoId, String motivo) {
    verificador.exigirAcao(Acao.CONCILIAR);
    String motivoLimpo = exigirMotivo(motivo);
    LancamentoExtrato lancamento = buscarLancamento(lancamentoId);
    lancamento.marcarIgnorado(usuarioConciliador(), motivoLimpo);
    return lancamento;
  }

  private LancamentoExtrato buscarLancamento(Long lancamentoId) {
    LancamentoExtrato lancamento =
        lancamentos
            .findById(lancamentoId)
            .orElseThrow(
                () -> new RegistroNaoEncontradoException("Lançamento do extrato não encontrado."));
    if (fechamentos.existsByMes(lancamento.getData().withDayOfMonth(1))) {
      throw new CampoInvalidoException(
          "lancamentoId", "Mês fechado não permite alterar conciliação (regra B09).");
    }
    return lancamento;
  }

  private static String exigirMotivo(String motivo) {
    if (motivo == null || motivo.isBlank()) {
      throw new CampoInvalidoException("motivo", "Informe o motivo da conciliação manual.");
    }
    return motivo.trim();
  }

  /** Lista despesas candidatas para um lançamento de saída (usado também na tela manual). */
  @Transactional(readOnly = true)
  public List<Despesa> candidatasDespesa(LancamentoExtrato lancamento) {
    if (!lancamento.isSaida()) {
      return List.of();
    }
    LocalDate inicio = lancamento.getData().minusDays(TOLERANCIA_DIAS);
    LocalDate fim = lancamento.getData().plusDays(TOLERANCIA_DIAS);
    BigDecimal alvo = lancamento.valorAbsoluto();
    return despesas.findCandidatasConciliacao(lancamento.getConta().getId(), inicio, fim).stream()
        .filter(d -> valorCasa(d.getValorLiquido(), alvo))
        .filter(d -> !lancamentos.existsByDespesaId(d.getId()))
        .toList();
  }

  /** Lista entradas candidatas para um lançamento de crédito. */
  @Transactional(readOnly = true)
  public List<Entrada> candidatasEntrada(LancamentoExtrato lancamento) {
    if (!lancamento.isEntrada()) {
      return List.of();
    }
    LocalDate inicio = lancamento.getData().minusDays(TOLERANCIA_DIAS);
    LocalDate fim = lancamento.getData().plusDays(TOLERANCIA_DIAS);
    BigDecimal alvo = lancamento.valorAbsoluto();
    return entradas.findCandidatasConciliacao(lancamento.getConta().getId(), inicio, fim).stream()
        .filter(e -> valorCasa(e.getValor(), alvo))
        .filter(e -> !lancamentos.existsByEntradaId(e.getId()))
        .toList();
  }

  private StatusConciliacao conciliarSaida(
      LancamentoExtrato lancamento,
      Usuario autor,
      Set<Long> despesasUsadas,
      Set<String> transferenciasUsadas) {
    Long contaId = lancamento.getConta().getId();
    LocalDate inicio = lancamento.getData().minusDays(TOLERANCIA_DIAS);
    LocalDate fim = lancamento.getData().plusDays(TOLERANCIA_DIAS);
    BigDecimal alvo = lancamento.valorAbsoluto();

    List<Despesa> despCandidatas =
        despesas.findCandidatasConciliacao(contaId, inicio, fim).stream()
            .filter(d -> !despesasUsadas.contains(d.getId()))
            .filter(d -> valorCasa(d.getValorLiquido(), alvo))
            .filter(d -> !lancamentos.existsByDespesaId(d.getId()))
            .toList();

    if (despCandidatas.size() == 1) {
      Despesa escolhida = despCandidatas.get(0);
      despesasUsadas.add(escolhida.getId());
      lancamento.conciliarComDespesa(escolhida, MetodoConciliacao.AUTOMATICO, autor, null);
      escolhida.marcarConciliada();
      return StatusConciliacao.CONCILIADO;
    }
    if (despCandidatas.size() > 1) {
      lancamento.marcarAmbiguo();
      return StatusConciliacao.AMBIGUO;
    }

    List<TransferenciaInterna> transfCandidatas =
        transferencias.findCandidatasSaidaConciliacao(contaId, inicio, fim).stream()
            .filter(t -> !transferenciasUsadas.contains(chaveTransferencia(t.getId(), contaId)))
            .filter(t -> valorCasa(t.getValor(), alvo) || valorCasa(t.valorBruto(), alvo))
            .filter(t -> !lancamentos.existsByTransferenciaIdAndContaId(t.getId(), contaId))
            .toList();

    if (transfCandidatas.size() == 1) {
      TransferenciaInterna escolhida = transfCandidatas.get(0);
      transferenciasUsadas.add(chaveTransferencia(escolhida.getId(), contaId));
      lancamento.conciliarComTransferencia(escolhida, MetodoConciliacao.AUTOMATICO, autor, null);
      escolhida.marcarConciliada();
      return StatusConciliacao.CONCILIADO;
    }
    if (transfCandidatas.size() > 1) {
      lancamento.marcarAmbiguo();
      return StatusConciliacao.AMBIGUO;
    }

    lancamento.marcarSemCorrespondente();
    return StatusConciliacao.SEM_CORRESPONDENTE;
  }

  private StatusConciliacao conciliarEntrada(
      LancamentoExtrato lancamento,
      Usuario autor,
      Set<Long> entradasUsadas,
      Set<String> transferenciasUsadas) {
    Long contaId = lancamento.getConta().getId();
    LocalDate inicio = lancamento.getData().minusDays(TOLERANCIA_DIAS);
    LocalDate fim = lancamento.getData().plusDays(TOLERANCIA_DIAS);
    BigDecimal alvo = lancamento.valorAbsoluto();

    List<Entrada> entCandidatas =
        entradas.findCandidatasConciliacao(contaId, inicio, fim).stream()
            .filter(e -> !entradasUsadas.contains(e.getId()))
            .filter(e -> valorCasa(e.getValor(), alvo))
            .filter(e -> !lancamentos.existsByEntradaId(e.getId()))
            .toList();

    if (entCandidatas.size() == 1) {
      Entrada escolhida = entCandidatas.get(0);
      entradasUsadas.add(escolhida.getId());
      lancamento.conciliarComEntrada(escolhida, MetodoConciliacao.AUTOMATICO, autor, null);
      escolhida.marcarConciliada();
      return StatusConciliacao.CONCILIADO;
    }
    if (entCandidatas.size() > 1) {
      lancamento.marcarAmbiguo();
      return StatusConciliacao.AMBIGUO;
    }

    List<TransferenciaInterna> transfCandidatas =
        transferencias.findCandidatasEntradaConciliacao(contaId, inicio, fim).stream()
            .filter(t -> !transferenciasUsadas.contains(chaveTransferencia(t.getId(), contaId)))
            .filter(t -> valorCasa(t.getValor(), alvo))
            .filter(t -> !lancamentos.existsByTransferenciaIdAndContaId(t.getId(), contaId))
            .toList();

    if (transfCandidatas.size() == 1) {
      TransferenciaInterna escolhida = transfCandidatas.get(0);
      transferenciasUsadas.add(chaveTransferencia(escolhida.getId(), contaId));
      lancamento.conciliarComTransferencia(escolhida, MetodoConciliacao.AUTOMATICO, autor, null);
      escolhida.marcarConciliada();
      return StatusConciliacao.CONCILIADO;
    }
    if (transfCandidatas.size() > 1) {
      lancamento.marcarAmbiguo();
      return StatusConciliacao.AMBIGUO;
    }

    lancamento.marcarSemCorrespondente();
    return StatusConciliacao.SEM_CORRESPONDENTE;
  }

  private static boolean valorCasa(BigDecimal a, BigDecimal b) {
    if (a == null || b == null) {
      return false;
    }
    return a.subtract(b).abs().compareTo(TOLERANCIA_VALOR) < 0;
  }

  private static String chaveTransferencia(Long transferenciaId, Long contaId) {
    return transferenciaId + ":" + contaId;
  }

  private Usuario usuarioConciliador() {
    Usuario atual = usuarioAtual.obter();
    if (atual.getId() != null) {
      return usuarios.getReferenceById(atual.getId());
    }
    return usuarios.findByEmail(atual.getEmail()).orElse(null);
  }
}
