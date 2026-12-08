package br.com.condominio.financeiro.extrato;

import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaRepository;
import br.com.condominio.financeiro.entrada.Entrada;
import br.com.condominio.financeiro.entrada.EntradaRepository;
import br.com.condominio.financeiro.entrada.TransferenciaInterna;
import br.com.condominio.financeiro.entrada.TransferenciaInternaRepository;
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
 * Conciliação automática de lançamentos de extrato bancário com despesas, entradas e transferências
 * internas (FIN-051). Tolerância: mesma conta, diferença de valor menor que R$ 0,01 e data a até 3
 * dias.
 */
@Service
public class ConciliacaoService {

  public static final int TOLERANCIA_DIAS = 3;
  private static final BigDecimal TOLERANCIA_VALOR = new BigDecimal("0.01");

  private final LancamentoExtratoRepository lancamentos;
  private final DespesaRepository despesas;
  private final EntradaRepository entradas;
  private final TransferenciaInternaRepository transferencias;
  private final UsuarioRepository usuarios;
  private final UsuarioAtual usuarioAtual;
  private final VerificadorPerfil verificador;

  public ConciliacaoService(
      LancamentoExtratoRepository lancamentos,
      DespesaRepository despesas,
      EntradaRepository entradas,
      TransferenciaInternaRepository transferencias,
      UsuarioRepository usuarios,
      UsuarioAtual usuarioAtual,
      VerificadorPerfil verificador) {
    this.lancamentos = lancamentos;
    this.despesas = despesas;
    this.entradas = entradas;
    this.transferencias = transferencias;
    this.usuarios = usuarios;
    this.usuarioAtual = usuarioAtual;
    this.verificador = verificador;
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

    for (LancamentoExtrato lancamento : pendentes) {
      StatusConciliacao resultado =
          lancamento.isSaida()
              ? conciliarSaida(lancamento, autor, despesasUsadas, transferenciasUsadas)
              : conciliarEntrada(lancamento, autor, entradasUsadas, transferenciasUsadas);
      switch (resultado) {
        case CONCILIADO -> conciliados++;
        case AMBIGUO -> ambiguos++;
        case SEM_CORRESPONDENTE -> semCorrespondente.add(lancamento);
        default -> {
          // não ocorre no fluxo automático
        }
      }
    }
    return new ResumoConciliacao(
        conciliados, ambiguos, semCorrespondente.size(), List.copyOf(semCorrespondente));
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
