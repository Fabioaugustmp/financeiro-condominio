package br.com.condominio.financeiro.seguranca;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.comum.RevisaoAuditoria;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.List;
import java.util.UUID;
import org.hibernate.envers.AuditReaderFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Auditoria com o usuário vindo do login (UsuarioAtualSeguranca), sem o usuário fixo dos outros
 * testes. A busca do autor acontecia dentro do flush e disparava outro flush, em recursão, até
 * estourar a pilha: qualquer edição feita por um usuário logado dava erro 500.
 */
class AuditoriaComLoginTest extends IntegracaoTest {

  @Autowired UsuarioRepository usuarios;
  @Autowired TransactionTemplate transacao;

  @PersistenceContext EntityManager em;

  @AfterEach
  void limparLogin() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void edicaoPorUsuarioLogadoGravaOAutorSemRecursao() {
    String sufixo = UUID.randomUUID().toString().substring(0, 8);
    Usuario autor =
        usuarios.saveAndFlush(
            Usuario.novo("logado-" + sufixo + "@condominio.com", "Logado", Perfil.FINANCEIRO));
    Long id =
        usuarios
            .saveAndFlush(
                Usuario.novo(
                    "alvo-" + sufixo + "@condominio.com", "Nome Original", Perfil.LANCADOR))
            .getId();

    SecurityContextHolder.getContext()
        .setAuthentication(
            UsernamePasswordAuthenticationToken.authenticated(
                autor.getEmail(), null, List.of(new SimpleGrantedAuthority("ROLE_FINANCEIRO"))));

    transacao.executeWithoutResult(
        status -> usuarios.findById(id).orElseThrow().alterarNome("Nome Alterado"));

    transacao.executeWithoutResult(status -> {
      var leitor = AuditReaderFactory.get(em);
      List<Number> revisoes = leitor.getRevisions(Usuario.class, id);
      RevisaoAuditoria ultima =
          leitor.findRevision(RevisaoAuditoria.class, revisoes.get(revisoes.size() - 1));
      assertThat(ultima.getEmail()).isEqualTo(autor.getEmail());
      assertThat(usuarios.findById(id).orElseThrow().getNome()).isEqualTo("Nome Alterado");
    });
  }
}
