package br.com.condominio.financeiro.notificacao;

import br.com.condominio.financeiro.comum.Formatadores;
import br.com.condominio.financeiro.fechamento.Fechamento;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/** Envia notificações por e-mail relacionadas ao fechamento mensal (FIN-056, FIN-061). */
@Service
public class NotificacaoFechamentoService {

  private final EmailService emailService;
  private final UsuarioRepository usuarios;
  private final Formatadores fmt;

  public NotificacaoFechamentoService(
      EmailService emailService, UsuarioRepository usuarios, Formatadores fmt) {
    this.emailService = emailService;
    this.usuarios = usuarios;
    this.fmt = fmt;
  }

  public void notificarMesAssinado(Fechamento fechamento) {
    List<String> destinatarios =
        usuarios.findByAtivoTrueOrderByNomeAsc().stream().map(Usuario::getEmail).toList();
    if (destinatarios.isEmpty()) {
      return;
    }
    String mesFormatado = fmt.competencia(fechamento.getMes());
    Map<String, Object> vars = new LinkedHashMap<>();
    vars.put("mes", mesFormatado);
    vars.put("fechadoPor", fechamento.getFechadoPor().getNome());
    vars.put("assinadoPor", fechamento.getAssinadoPor().getNome());
    emailService.agendarEnvio(
        destinatarios,
        "Fechamento de " + mesFormatado + " assinado e publicado",
        "mes-assinado",
        vars);
  }
}
