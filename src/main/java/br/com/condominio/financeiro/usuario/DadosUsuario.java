package br.com.condominio.financeiro.usuario;

/** Dados de um usuário vindos do formulário. */
public record DadosUsuario(String email, String nome, Perfil perfil, boolean ativo) {}
