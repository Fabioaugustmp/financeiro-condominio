package br.com.condominio.financeiro.notificacao;

import br.com.condominio.financeiro.comum.Formatadores;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.OrigemRecurso;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Orquestra os e-mails automáticos do fluxo de lançamento e aprovação de despesas (FIN-045):
 * despesa lançada → FINANCEIRO; 1ª de 2 aprovações → SINDICO; aprovada ou recusada → quem lançou;
 * origem fundo de reserva → SINDICO e REVISOR.
 */
@Service
public class NotificacaoAprovacaoService {

  private final EmailService emailService;
  private final UsuarioRepository usuarios;
  private final Formatadores fmt;

  public NotificacaoAprovacaoService(
      EmailService emailService, UsuarioRepository usuarios, Formatadores fmt) {
    this.emailService = emailService;
    this.usuarios = usuarios;
    this.fmt = fmt;
  }

  public void notificarDespesaLancada(Despesa despesa) {
    Map<String, Object> vars = variaveisBasicas(despesa);

    List<String> financeiros = emailsPorPerfis(List.of(Perfil.FINANCEIRO));
    emailService.agendarEnvio(
        financeiros,
        "Nova despesa para aprovação: "
            + despesa.getCodigo()
            + " — "
            + despesa.getFornecedor().getNome(),
        "despesa-lancada",
        vars);

    if (despesa.getOrigemRecurso() == OrigemRecurso.FUNDO_RESERVA) {
      List<String> sindicoERevisor = emailsPorPerfis(List.of(Perfil.SINDICO, Perfil.REVISOR));
      emailService.agendarEnvio(
          sindicoERevisor,
          "Aviso de Fundo de Reserva: "
              + despesa.getCodigo()
              + " — "
              + despesa.getFornecedor().getNome(),
          "despesa-fundo-reserva",
          vars);
    }
  }

  public void notificarPrimeiraDeDuasAprovacoes(Despesa despesa, Usuario aprovador) {
    Map<String, Object> vars = variaveisBasicas(despesa);
    vars.put("aprovador", aprovador.getNome());

    List<String> sindicos = emailsPorPerfis(List.of(Perfil.SINDICO));
    emailService.agendarEnvio(
        sindicos,
        "Aguardando 2ª aprovação: "
            + despesa.getCodigo()
            + " — "
            + despesa.getFornecedor().getNome(),
        "despesa-segunda-aprovacao",
        vars);
  }

  public void notificarDespesaAprovada(Despesa despesa) {
    Usuario lancador = despesa.getLancadoPor();
    if (lancador == null || !lancador.isAtivo()) {
      return;
    }
    emailService.agendarEnvio(
        List.of(lancador.getEmail()),
        "Despesa aprovada: " + despesa.getCodigo() + " — " + despesa.getFornecedor().getNome(),
        "despesa-aprovada",
        variaveisBasicas(despesa));
  }

  public void notificarDespesaRecusada(Despesa despesa, Usuario avaliador, String motivo) {
    Usuario lancador = despesa.getLancadoPor();
    if (lancador == null || !lancador.isAtivo()) {
      return;
    }
    Map<String, Object> vars = variaveisBasicas(despesa);
    vars.put("avaliador", avaliador.getNome());
    vars.put("motivo", motivo.trim());
    emailService.agendarEnvio(
        List.of(lancador.getEmail()),
        "Despesa recusada: " + despesa.getCodigo() + " — " + despesa.getFornecedor().getNome(),
        "despesa-recusada",
        vars);
  }

  private List<String> emailsPorPerfis(List<Perfil> perfis) {
    return usuarios.findByPerfilInAndAtivoTrueOrderByNomeAsc(perfis).stream()
        .map(Usuario::getEmail)
        .toList();
  }

  private Map<String, Object> variaveisBasicas(Despesa despesa) {
    Map<String, Object> vars = new LinkedHashMap<>();
    vars.put("codigo", despesa.getCodigo());
    vars.put("fornecedor", despesa.getFornecedor().getNome());
    vars.put("categoria", despesa.getCategoria().getNome());
    vars.put("competencia", fmt.competencia(despesa.getCompetencia()));
    vars.put("valorTotal", fmt.dinheiro(despesa.getValorTotal()));
    vars.put("descricao", despesa.getDescricao());
    return vars;
  }
}
