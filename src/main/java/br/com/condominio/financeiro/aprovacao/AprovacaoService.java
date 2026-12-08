package br.com.condominio.financeiro.aprovacao;

import br.com.condominio.financeiro.alerta.AlertaService;
import br.com.condominio.financeiro.cadastro.alcada.Alcada;
import br.com.condominio.financeiro.cadastro.alcada.AlcadaRepository;
import br.com.condominio.financeiro.cadastro.fornecedor.SituacaoFornecedor;
import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.comum.RegistroNaoEncontradoException;
import br.com.condominio.financeiro.despesa.ComprovanteRepository;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaRepository;
import br.com.condominio.financeiro.despesa.StatusDespesa;
import br.com.condominio.financeiro.despesa.TipoComprovante;
import br.com.condominio.financeiro.usuario.Acao;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtual;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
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
      Clock clock) {
    this.despesas = despesas;
    this.aprovacoes = aprovacoes;
    this.alcadas = alcadas;
    this.comprovantes = comprovantes;
    this.usuarios = usuarios;
    this.usuarioAtual = usuarioAtual;
    this.verificador = verificador;
    this.alertaService = alertaService;
    this.clock = clock;
  }

  public static int aprovacoesExigidas(Despesa despesa, Alcada alcada) {
    return despesa.getValorLiquido().compareTo(alcada.getLimiteUmaAprovacao()) <= 0 ? 1 : 2;
  }

  public static boolean acimaDoLimiteAssembleia(Despesa despesa, Alcada alcada) {
    return despesa.getValorLiquido().compareTo(alcada.getLimiteAssembleia()) > 0;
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
