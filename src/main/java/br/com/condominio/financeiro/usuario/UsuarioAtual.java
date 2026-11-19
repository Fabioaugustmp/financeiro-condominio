package br.com.condominio.financeiro.usuario;

import java.util.Optional;

/**
 * Quem está agindo no sistema. Todo código que precisa saber o autor (lançamento, aprovação,
 * fechamento, histórico) usa só esta interface, nunca a sessão ou a requisição.
 *
 * <p>A implementação provisória lê o seletor de usuário da sessão (FIN-009). Na fase 7 ela é
 * trocada pelo login Google (FIN-075), sem mudar quem usa a interface.
 */
public interface UsuarioAtual {

  /** Usuário que está agindo, se houver. */
  Optional<Usuario> atual();

  /**
   * Usuário que está agindo. Lança {@link UsuarioNaoEscolhidoException} se ninguém foi escolhido.
   */
  default Usuario obter() {
    return atual().orElseThrow(UsuarioNaoEscolhidoException::new);
  }

  /** Perfil do usuário que está agindo. */
  default Perfil perfil() {
    return obter().getPerfil();
  }
}
