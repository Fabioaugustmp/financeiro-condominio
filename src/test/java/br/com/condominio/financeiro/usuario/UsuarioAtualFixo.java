package br.com.condominio.financeiro.usuario;

import java.util.Optional;

/**
 * {@link UsuarioAtual} para os testes: o cenário define quem está agindo, sem sessão nem seletor.
 * Só vale nos testes que importam {@link UsuarioAtualFixoConfig}.
 */
public class UsuarioAtualFixo implements UsuarioAtual {

  private Usuario usuario;
  private final ThreadLocal<Usuario> porThread = new ThreadLocal<>();

  public void definir(Usuario usuario) {
    this.usuario = usuario;
  }

  public void limpar() {
    this.usuario = null;
    this.porThread.remove();
  }

  /** Define o usuário apenas para a thread atual (útil em testes de concorrência). */
  public void definirNaThread(Usuario usuario) {
    this.porThread.set(usuario);
  }

  public void limparNaThread() {
    this.porThread.remove();
  }

  @Override
  public Optional<Usuario> atual() {
    Usuario daThread = porThread.get();
    return daThread != null ? Optional.of(daThread) : Optional.ofNullable(usuario);
  }
}
