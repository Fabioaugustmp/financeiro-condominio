package br.com.condominio.financeiro.comum;

import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtual;
import org.hibernate.envers.RevisionListener;
import org.springframework.beans.factory.annotation.Autowired;

/** Grava o e-mail de quem alterou em cada revisão do Envers. */
public class RevisaoListener implements RevisionListener {

  @Autowired private UsuarioAtual usuarioAtual;

  @Override
  public void newRevision(Object revisao) {
    ((RevisaoAuditoria) revisao).setEmail(usuarioAtual.atual().map(Usuario::getEmail).orElse(null));
  }
}
