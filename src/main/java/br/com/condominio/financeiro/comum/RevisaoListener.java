package br.com.condominio.financeiro.comum;

import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtual;
import org.hibernate.envers.RevisionListener;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;

/** Grava o e-mail de quem alterou em cada revisão do Envers. */
public class RevisaoListener implements RevisionListener {

  // ObjectProvider evita ciclo na criação do EntityManagerFactory quando UsuarioAtual depende de
  // um repositório JPA (caso do UsuarioAtualSessao).
  @Autowired private ObjectProvider<UsuarioAtual> usuarioAtual;

  @Override
  public void newRevision(Object revisao) {
    UsuarioAtual atual = usuarioAtual == null ? null : usuarioAtual.getIfAvailable();
    String email = atual == null ? null : atual.atual().map(Usuario::getEmail).orElse(null);
    ((RevisaoAuditoria) revisao).setEmail(email);
  }
}
