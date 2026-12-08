package br.com.condominio.financeiro.notificacao;

import br.com.condominio.financeiro.comum.Formatadores;
import br.com.condominio.financeiro.extrato.LancamentoExtrato;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Envia avisos por e-mail ao {@code FINANCEIRO} e ao {@code SINDICO} para cada saída do extrato
 * bancário sem lançamento correspondente no sistema (FIN-053).
 */
@Service
public class NotificacaoExtratoService {

  private final EmailService emailService;
  private final UsuarioRepository usuarios;
  private final Formatadores fmt;

  public NotificacaoExtratoService(
      EmailService emailService, UsuarioRepository usuarios, Formatadores fmt) {
    this.emailService = emailService;
    this.usuarios = usuarios;
    this.fmt = fmt;
  }

  public void notificarSaidasSemCorrespondente(List<LancamentoExtrato> lancamentos) {
    List<LancamentoExtrato> saidas =
        lancamentos.stream().filter(LancamentoExtrato::isSaida).toList();
    if (saidas.isEmpty()) {
      return;
    }
    List<String> destinatarios =
        usuarios
            .findByPerfilInAndAtivoTrueOrderByNomeAsc(List.of(Perfil.FINANCEIRO, Perfil.SINDICO))
            .stream()
            .map(Usuario::getEmail)
            .toList();
    if (destinatarios.isEmpty()) {
      return;
    }
    for (LancamentoExtrato lancamento : saidas) {
      Map<String, Object> vars = new LinkedHashMap<>();
      vars.put("conta", lancamento.getConta().getNome());
      vars.put("data", fmt.data(lancamento.getData()));
      vars.put("valor", fmt.dinheiro(lancamento.valorAbsoluto()));
      vars.put("memo", lancamento.getMemo());
      vars.put("fitid", lancamento.getFitid());
      String assunto =
          "Saída no extrato sem lançamento: "
              + fmt.dinheiro(lancamento.valorAbsoluto())
              + " — "
              + lancamento.getConta().getNome();
      emailService.agendarEnvio(destinatarios, assunto, "extrato-sem-correspondente", vars);
    }
  }
}
