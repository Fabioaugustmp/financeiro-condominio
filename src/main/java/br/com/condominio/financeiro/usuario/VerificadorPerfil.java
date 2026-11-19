package br.com.condominio.financeiro.usuario;

import br.com.condominio.financeiro.comum.AcessoNegadoException;
import java.util.Arrays;
import org.springframework.stereotype.Component;

/**
 * Permissão por perfil, verificada nos serviços (FIN-010). Não substitui a segurança da fase 7:
 * continua valendo depois do login.
 */
@Component
public class VerificadorPerfil {

  private final UsuarioAtual usuarioAtual;

  public VerificadorPerfil(UsuarioAtual usuarioAtual) {
    this.usuarioAtual = usuarioAtual;
  }

  /** Lança {@link AcessoNegadoException} se o usuário atual não tiver um destes perfis. */
  public void exigir(Perfil... permitidos) {
    Perfil atual = usuarioAtual.perfil();
    if (!Arrays.asList(permitidos).contains(atual)) {
      throw new AcessoNegadoException();
    }
  }

  /** Lança {@link AcessoNegadoException} se o perfil atual não puder fazer a ação. */
  public void exigirAcao(Acao acao) {
    exigir(acao.perfisPermitidos().toArray(new Perfil[0]));
  }

  /**
   * Para esconder itens de menu e botões. Sem usuário escolhido, nada é permitido. Os serviços
   * continuam verificando com {@link #exigirAcao}.
   */
  public boolean pode(Acao acao) {
    return usuarioAtual
        .atual()
        .map(usuario -> acao.perfisPermitidos().contains(usuario.getPerfil()))
        .orElse(false);
  }
}
