package br.com.condominio.financeiro.alerta;

import br.com.condominio.financeiro.comum.CampoInvalidoException;
import br.com.condominio.financeiro.comum.RegistroNaoEncontradoException;
import br.com.condominio.financeiro.comum.lista.BuscaTexto;
import br.com.condominio.financeiro.comum.lista.ConsultaLista;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.StatusDespesa;
import br.com.condominio.financeiro.usuario.Acao;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtual;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Executa as regras de alerta (A01–A10) ao salvar ou mudar o status de uma despesa, sem duplicar
 * alertas iguais, e permite registrar resposta mantendo o alerta visível (FIN-034).
 */
@Service
public class AlertaService {

  private final AlertaRepository alertas;
  private final List<RegraAlerta> regras;
  private final UsuarioRepository usuarios;
  private final UsuarioAtual usuarioAtual;
  private final VerificadorPerfil verificador;
  private final Clock clock;

  public AlertaService(
      AlertaRepository alertas,
      List<RegraAlerta> regras,
      UsuarioRepository usuarios,
      UsuarioAtual usuarioAtual,
      VerificadorPerfil verificador,
      Clock clock) {
    this.alertas = alertas;
    this.regras = List.copyOf(regras);
    this.usuarios = usuarios;
    this.usuarioAtual = usuarioAtual;
    this.verificador = verificador;
    this.clock = clock;
  }

  /**
   * Roda todas as regras de alerta registradas para a despesa e persiste apenas os alertas novos
   * (sem duplicar alerta com a mesma regra e mensagem para a mesma despesa).
   */
  @Transactional
  public List<Alerta> avaliar(Despesa despesa) {
    List<Alerta> criados = new ArrayList<>();
    for (RegraAlerta regra : regras) {
      for (AlertaDetectado detectado : regra.avaliar(despesa)) {
        registrarSeNovo(despesa, detectado.regra(), detectado.mensagem()).ifPresent(criados::add);
      }
    }
    return criados;
  }

  /** Registra um alerta específico de forma idempotente (usado também na migração e em eventos). */
  @Transactional
  public java.util.Optional<Alerta> registrarSeNovo(
      Despesa despesa, String regra, String mensagem) {
    String codigo = regra.trim();
    String texto = mensagem.trim();
    if (alertas.existsByDespesaIdAndRegraAndMensagem(despesa.getId(), codigo, texto)) {
      return java.util.Optional.empty();
    }
    return java.util.Optional.of(alertas.save(Alerta.novo(despesa, codigo, texto)));
  }

  /**
   * Lista paginada no banco com busca, filtros e ordenação (FIN-100). "Pendentes" segue a mesma
   * regra do contador do menu: sem resposta e despesa não cancelada.
   */
  @Transactional(readOnly = true)
  public Page<Alerta> pesquisar(FiltroAlertas filtro, ConsultaLista consulta) {
    verificador.exigirAcao(Acao.VISUALIZAR);
    Specification<Alerta> spec =
        (root, query, cb) -> {
          boolean contagem =
              query.getResultType() == Long.class || query.getResultType() == long.class;
          Join<Object, Object> despesa;
          Join<Object, Object> fornecedor;
          if (contagem) {
            despesa = root.join("despesa");
            fornecedor = despesa.join("fornecedor");
          } else {
            @SuppressWarnings("unchecked")
            Join<Object, Object> d = (Join<Object, Object>) root.fetch("despesa");
            @SuppressWarnings("unchecked")
            Join<Object, Object> f = (Join<Object, Object>) d.fetch("fornecedor");
            root.fetch("respondidoPor", JoinType.LEFT);
            despesa = d;
            fornecedor = f;
          }
          List<Predicate> predicados = new ArrayList<>();
          if (FiltroAlertas.PENDENTES.equals(filtro.situacaoValida())) {
            predicados.add(cb.isNull(root.get("respondidoEm")));
            predicados.add(cb.notEqual(despesa.get("status"), StatusDespesa.CANCELADA));
          } else if (FiltroAlertas.RESPONDIDOS.equals(filtro.situacaoValida())) {
            predicados.add(cb.isNotNull(root.get("respondidoEm")));
          }
          if (filtro.regraValida() != null) {
            predicados.add(cb.equal(root.get("regra"), filtro.regraValida()));
          }
          Predicate busca =
              BuscaTexto.contem(
                  cb,
                  filtro.busca(),
                  despesa.<String>get("codigo"),
                  fornecedor.<String>get("nome"),
                  root.<String>get("mensagem"),
                  root.<String>get("resposta"));
          if (busca != null) {
            predicados.add(busca);
          }
          return cb.and(predicados.toArray(new Predicate[0]));
        };
    return consulta.executar(p -> alertas.findAll(spec, p));
  }

  /** Regras que já geraram algum alerta, para o filtro da lista. */
  @Transactional(readOnly = true)
  public List<String> regrasExistentes() {
    return alertas.findRegrasDistintas();
  }

  @Transactional(readOnly = true)
  public List<Alerta> listar(boolean apenasPendentes) {
    verificador.exigirAcao(Acao.VISUALIZAR);
    return apenasPendentes ? alertas.findPendentesDetalhados() : alertas.findTodosDetalhados();
  }

  @Transactional(readOnly = true)
  public List<Alerta> listarPorDespesa(Long despesaId) {
    verificador.exigirAcao(Acao.VISUALIZAR);
    return alertas.findDetalhadosPorDespesa(despesaId);
  }

  @Transactional(readOnly = true)
  public Alerta buscar(Long id) {
    verificador.exigirAcao(Acao.VISUALIZAR);
    return alertas
        .findDetalhadoById(id)
        .orElseThrow(() -> new RegistroNaoEncontradoException("Alerta não encontrado."));
  }

  @Transactional
  public Alerta responder(Long id, String resposta) {
    verificador.exigirAcao(Acao.RESPONDER_ALERTA);
    if (resposta == null || resposta.isBlank()) {
      throw new CampoInvalidoException("resposta", "Escreva a resposta para este alerta.");
    }
    Alerta alerta = buscar(id);
    alerta.responder(resposta, usuarioRespondente(), OffsetDateTime.now(clock));
    return alerta;
  }

  private Usuario usuarioRespondente() {
    Usuario atual = usuarioAtual.obter();
    if (atual.getId() != null) {
      return usuarios.getReferenceById(atual.getId());
    }
    return usuarios.findByEmail(atual.getEmail()).orElse(null);
  }
}
