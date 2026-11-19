package br.com.condominio.financeiro.usuario;

import java.util.Optional;

/**
 * {@link UsuarioAtual} para os testes: o cenário define quem está agindo, sem sessão nem seletor.
 * Só vale nos testes que importam {@link UsuarioAtualFixoConfig}.
 */
public class UsuarioAtualFixo implements UsuarioAtual {

  private Usuario usuario;

  public void definir(Usuario usuario) {
    this.usuario = usuario;
  }

  public void limpar() {
    this.usuario = null;
  }

  @Override
  public Optional<Usuario> atual() {
    return Optional.ofNullable(usuario);
  }
}
