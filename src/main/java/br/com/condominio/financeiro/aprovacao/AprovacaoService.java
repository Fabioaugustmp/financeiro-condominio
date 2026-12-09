package br.com.condominio.financeiro.aprovacao;

import br.com.condominio.financeiro.alerta.Alerta;
import br.com.condominio.financeiro.alerta.AlertaRepository;
import br.com.condominio.financeiro.alerta.AlertaService;
import br.com.condominio.financeiro.cadastro.alcada.Alcada;
import br.com.condominio.financeiro.cadastro.alcada.AlcadaRepository;
import br.com.condominio.financeiro.cadastro.fornecedor.SituacaoFornecedor;
import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.comum.RegistroNaoEncontradoException;
import br.com.condominio.financeiro.despesa.Comprovante;
import br.com.condominio.financeiro.despesa.ComprovanteRepository;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaRepository;
import br.com.condominio.financeiro.despesa.StatusDespesa;
import br.com.condominio.financeiro.despesa.TipoComprovante;
import br.com.condominio.financeiro.notificacao.NotificacaoAprovacaoService;
import br.com.condominio.financeiro.usuario.Acao;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtual;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Serviço de aprovação e recusa de despesas (FIN-040). Usa bloqueio pessimista ({@code
 * PESSIMISTIC_WRITE}) sobre a despesa para evitar aprovações concorrentes inconsistentes.
 */
@Service
public class AprovacaoService {

  private final DespesaRepository despesas;
  private final AprovacaoRepository aprovacoes;
  private final AlcadaRepository alcadas;
  private final ComprovanteRepository comprovantes;
  private final UsuarioRepository usuarios;
  private final UsuarioAtual usuarioAtual;
  private final VerificadorPerfil verificador;
  private final AlertaService alertaService;
  private final AlertaRepository alertaRepository;
  private final NotificacaoAprovacaoService notificacaoAprovacao;
  private final Clock clock;

  public AprovacaoService(
      DespesaRepository despesas,
      AprovacaoRepository aprovacoes,
      AlcadaRepository alcadas,
      ComprovanteRepository comprovantes,
      UsuarioRepository usuarios,
      UsuarioAtual usuarioAtual,
      VerificadorPerfil verificador,
      AlertaService alertaService,
      AlertaRepository alertaRepository,
      NotificacaoAprovacaoService notificacaoAprovacao,
      Clock clock) {
    this.despesas = despesas;
    this.aprovacoes = aprovacoes;
    this.alcadas = alcadas;
    this.comprovantes = comprovantes;
    this.usuarios = usuarios;
    this.usuarioAtual = usuarioAtual;
    this.verificador = verificador;
    this.alertaService = alertaService;
    this.alertaRepository = alertaRepository;
    this.notificacaoAprovacao = notificacaoAprovacao;
    this.clock = clock;
  }

  public static int aprovacoesExigidas(Despesa despesa, Alcada alcada) {
    return despesa.getValorLiquido().abs().compareTo(alcada.getLimiteUmaAprovacao()) <= 0 ? 1 : 2;
  }

  public static boolean acimaDoLimiteAssembleia(Despesa despesa, Alcada alcada) {
    return despesa.getValorLiquido().abs().compareTo(alcada.getLimiteAssembleia()) > 0;
  }

  public static boolean mesmoUsuario(Usuario a, Usuario b) {
    if (a == null || b == null) {
      return false;
    }
    if (a.getId() != null && b.getId() != null && a.getId().equals(b.getId())) {
      return true;
    }
    return a.getEmail() != null
        && b.getEmail() != null
        && a.getEmail().equalsIgnoreCase(b.getEmail());
  }

  @Transactional(readOnly = true)
  public List<Aprovacao> listarPorDespesa(Long despesaId) {
    verificador.exigirAcao(Acao.VISUALIZAR);
    return aprovacoes.findDetalhadasPorDespesa(despesaId);
  }

  /** Monta o estado do painel de aprovação e linha do tempo para a ficha da despesa (FIN-042). */
  @Transactional(readOnly = true)
  public PainelAprovacao painelDaDespesa(Long despesaId) {
    verificador.exigirAcao(Acao.VISUALIZAR);
    Despesa despesa =
        despesas
            .findById(despesaId)
            .orElseThrow(() -> new RegistroNaoEncontradoException("Despesa não encontrada."));
    List<Aprovacao> historico = aprovacoes.findDetalhadasPorDespesa(despesaId);
    List<Aprovacao> apenasAprovadas =
        historico.stream().filter(a -> a.getDecisao() == DecisaoAprovacao.APROVADA).toList();

    var alcadaOpt = alcadas.findFirstByOrderByVigenteDesdeDesc();
    int exigidas = alcadaOpt.map(a -> aprovacoesExigidas(despesa, a)).orElse(0);

    boolean podeAprovar = false;
    if (alcadaOpt.isPresent()
        && verificador.pode(Acao.APROVAR_DESPESA)
        && despesa.getStatus() == StatusDespesa.LANCADA) {
      Usuario atual = usuarioAtual.obter();
      boolean lancadaPeloMesmo = mesmoUsuario(atual, despesa.getLancadoPor());
      boolean jaAprovouUsuario =
          apenasAprovadas.stream().anyMatch(a -> mesmoUsuario(a.getUsuario(), atual));
      boolean jaAprovouPerfil =
          exigidas == 2
              && apenasAprovadas.stream()
                  .anyMatch(a -> a.getPerfilNoMomento() == atual.getPerfil());
      podeAprovar = !lancadaPeloMesmo && !jaAprovouUsuario && !jaAprovouPerfil;
    }

    return new PainelAprovacao(
        despesa.getId(),
        despesa.getStatus(),
        historico,
        apenasAprovadas.size(),
        exigidas,
        podeAprovar,
        null,
        null);
  }

  /**
   * Lista a fila "A aprovar" com apenas as despesas que o usuário atual pode aprovar (FIN-041).
   * Para 2 aprovações, o SÍNDICO vê apenas as que já receberam a 1ª aprovação do FINANCEIRO.
   */
  @Transactional(readOnly = true)
  public List<ItemFilaAprovacao> listarFila(FiltroFilaAprovacao filtro) {
    verificador.exigirAcao(Acao.APROVAR_DESPESA);
    Usuario atual = usuarioAtual.obter();
    Perfil perfil = atual.getPerfil();
    Alcada alcada = alcadaVigente();

    List<Despesa> candidatas = despesas.findAguardandoAprovacao();
    if (candidatas.isEmpty()) {
      return List.of();
    }

    List<Long> ids = candidatas.stream().map(Despesa::getId).toList();
    Map<Long, List<Aprovacao>> aprovacoesPorDespesa = new LinkedHashMap<>();
    for (Aprovacao a : aprovacoes.findDetalhadasPorDespesas(ids)) {
      if (a.getDecisao() == DecisaoAprovacao.APROVADA) {
        aprovacoesPorDespesa.computeIfAbsent(a.getDespesa().getId(), k -> new ArrayList<>()).add(a);
      }
    }
    Map<Long, List<Alerta>> alertasPorDespesa = new LinkedHashMap<>();
    for (Alerta a : alertaRepository.findPorDespesas(ids)) {
      alertasPorDespesa.computeIfAbsent(a.getDespesa().getId(), k -> new ArrayList<>()).add(a);
    }
    Map<Long, List<Comprovante>> comprovantesPorDespesa = new LinkedHashMap<>();
    for (Comprovante c : comprovantes.findByDespesaIdInOrderByIdAsc(ids)) {
      comprovantesPorDespesa.computeIfAbsent(c.getDespesa().getId(), k -> new ArrayList<>()).add(c);
    }

    List<ItemFilaAprovacao> itens = new ArrayList<>();
    for (Despesa d : candidatas) {
      if (mesmoUsuario(atual, d.getLancadoPor())) {
        continue;
      }
      List<Aprovacao> aprs = aprovacoesPorDespesa.getOrDefault(d.getId(), List.of());
      if (aprs.stream().anyMatch(a -> mesmoUsuario(a.getUsuario(), atual))) {
        continue;
      }
      int exigidas = aprovacoesExigidas(d, alcada);
      boolean temFinanceiro =
          aprs.stream().anyMatch(a -> a.getPerfilNoMomento() == Perfil.FINANCEIRO);
      boolean temSindico = aprs.stream().anyMatch(a -> a.getPerfilNoMomento() == Perfil.SINDICO);

      if (!elegivelParaFila(perfil, exigidas, temFinanceiro, temSindico)) {
        continue;
      }

      List<Alerta> listaAlertas = alertasPorDespesa.getOrDefault(d.getId(), List.of());
      boolean acimaDoLimite = exigidas == 2;
      if (filtro == FiltroFilaAprovacao.COM_ALERTA && listaAlertas.isEmpty()) {
        continue;
      }
      if (filtro == FiltroFilaAprovacao.ACIMA_DO_LIMITE && !acimaDoLimite) {
        continue;
      }

      itens.add(
          new ItemFilaAprovacao(
              d,
              aprs.size(),
              exigidas,
              acimaDoLimite,
              acimaDoLimiteAssembleia(d, alcada),
              listaAlertas,
              comprovantesPorDespesa.getOrDefault(d.getId(), List.of())));
    }
    return itens;
  }

  private static boolean elegivelParaFila(
      Perfil perfil, int exigidas, boolean temFinanceiro, boolean temSindico) {
    if (exigidas == 1) {
      return !temFinanceiro && !temSindico;
    }
    if (perfil == Perfil.FINANCEIRO) {
      return !temFinanceiro;
    }
    if (perfil == Perfil.SINDICO) {
      return temFinanceiro && !temSindico;
    }
    return false;
  }

  @Transactional
  public ResultadoAprovacao aprovar(Long despesaId) {
    verificador.exigirAcao(Acao.APROVAR_DESPESA);
    Usuario aprovador = resolverAprovador();
    Perfil perfil = aprovador.getPerfil();

    Despesa despesa =
        despesas
            .findByIdComLock(despesaId)
            .orElseThrow(() -> new RegistroNaoEncontradoException("Despesa não encontrada."));

    if (despesa.getStatus() != StatusDespesa.LANCADA) {
      throw new CampoInvalidoException("status", "Esta despesa não está aguardando aprovação.");
    }
    if (despesa.getFornecedor().getSituacao() != SituacaoFornecedor.ATIVO) {
      throw new CampoInvalidoException(
          "fornecedor", "Ative o fornecedor antes de aprovar esta despesa.");
    }
    if (mesmoUsuario(aprovador, despesa.getLancadoPor())) {
      throw new CampoInvalidoException("aprovador", "Quem lançou a despesa não pode aprová-la.");
    }

    Alcada alcada = alcadaVigente();
    int exigidas = aprovacoesExigidas(despesa, alcada);

    if (acimaDoLimiteAssembleia(despesa, alcada)
        && !comprovantes.existsByDespesaIdAndTipo(despesaId, TipoComprovante.ATA)) {
      throw new CampoInvalidoException(
          "comprovantes", "Despesas acima do limite de assembleia exigem comprovante do tipo Ata.");
    }

    List<Aprovacao> anteriores =
        aprovacoes.findDetalhadasPorDespesa(despesaId).stream()
            .filter(a -> a.getDecisao() == DecisaoAprovacao.APROVADA)
            .toList();

    for (Aprovacao anterior : anteriores) {
      if (mesmoUsuario(anterior.getUsuario(), aprovador)) {
        throw new CampoInvalidoException("aprovador", "Você já aprovou esta despesa.");
      }
      if (exigidas == 2 && anterior.getPerfilNoMomento() == perfil) {
        throw new CampoInvalidoException(
            "aprovador",
            "Já existe aprovação do perfil "
                + perfil.getRotulo()
                + " para esta despesa. Falta a aprovação do outro perfil.");
      }
    }

    Aprovacao salva =
        aprovacoes.saveAndFlush(
            Aprovacao.aprovada(despesa, aprovador, perfil, OffsetDateTime.now(clock)));

    int obtidas = anteriores.size() + 1;
    if (obtidas >= exigidas) {
      despesa.marcarAprovada();
      alertaService.avaliar(despesa);
      notificacaoAprovacao.notificarDespesaAprovada(despesa);
    } else if (obtidas == 1 && exigidas == 2) {
      notificacaoAprovacao.notificarPrimeiraDeDuasAprovacoes(despesa, aprovador);
    }

    return new ResultadoAprovacao(despesa, salva, obtidas, exigidas);
  }

  @Transactional
  public Aprovacao recusar(Long despesaId, String motivo) {
    verificador.exigirAcao(Acao.APROVAR_DESPESA);
    if (motivo == null || motivo.isBlank()) {
      throw new CampoInvalidoException("motivo", "Informe o motivo da recusa.");
    }
    Usuario aprovador = resolverAprovador();

    Despesa despesa =
        despesas
            .findByIdComLock(despesaId)
            .orElseThrow(() -> new RegistroNaoEncontradoException("Despesa não encontrada."));

    if (despesa.getStatus() != StatusDespesa.LANCADA) {
      throw new CampoInvalidoException("status", "Esta despesa não está aguardando aprovação.");
    }
    if (mesmoUsuario(aprovador, despesa.getLancadoPor())) {
      throw new CampoInvalidoException(
          "aprovador", "Quem lançou a despesa não pode recusá-la na aprovação.");
    }

    Aprovacao salva =
        aprovacoes.saveAndFlush(
            Aprovacao.recusada(
                despesa, aprovador, aprovador.getPerfil(), motivo, OffsetDateTime.now(clock)));
    despesa.marcarRecusada();
    notificacaoAprovacao.notificarDespesaRecusada(despesa, aprovador, motivo);
    return salva;
  }

  private Alcada alcadaVigente() {
    return alcadas
        .findFirstByOrderByVigenteDesdeDesc()
        .orElseThrow(() ->
            new CampoInvalidoException(
                "alcada",
                "Nenhuma alçada vigente cadastrada. Cadastre a alçada antes de aprovar despesas."));
  }

  private Usuario resolverAprovador() {
    Usuario atual = usuarioAtual.obter();
    if (atual.getId() != null) {
      return usuarios
          .findById(atual.getId())
          .orElseThrow(
              () -> new CampoInvalidoException("aprovador", "Usuário aprovador não encontrado."));
    }
    return usuarios
        .findByEmail(atual.getEmail())
        .orElseThrow(
            () -> new CampoInvalidoException("aprovador", "Usuário aprovador não encontrado."));
  }
}
