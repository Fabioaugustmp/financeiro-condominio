package br.com.condominio.financeiro.usuario;

/**
 * Dados de um usuário vindos do formulário. {@code senha} é opcional (em texto puro antes do hash).
 */
public record DadosUsuario(String email, String nome, Perfil perfil, boolean ativo, String senha) {

  public DadosUsuario(String email, String nome, Perfil perfil, boolean ativo) {
    this(email, nome, perfil, ativo, null);
  }
}
