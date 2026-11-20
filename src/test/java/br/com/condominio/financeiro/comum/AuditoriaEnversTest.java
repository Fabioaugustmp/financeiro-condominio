package br.com.condominio.financeiro.comum;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixo;
import br.com.condominio.financeiro.usuario.UsuarioAtualFixoConfig;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.List;
import org.hibernate.envers.AuditReaderFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * O Envers grava as revisões no commit da transação. Por isso cada alteração roda numa transação
 * própria, com commit, e só então o histórico é lido. Não usamos @Transactional aqui: um rollback
 * apagaria as revisões antes de a leitura acontecer.
 */
@Import(UsuarioAtualFixoConfig.class)
class AuditoriaEnversTest extends IntegracaoTest {

  @Autowired UsuarioRepository usuarios;
  @Autowired UsuarioAtualFixo usuarioAtual;
  @Autowired TransactionTemplate transacao;

  @PersistenceContext EntityManager em;

  @Test
  void alteracaoGeraDuasRevisoesComOAutorDeCadaUma() {
    Usuario primeiroAutor = Usuario.novo("autor-um@condominio.com", "Autor Um", Perfil.FINANCEIRO);
    Usuario segundoAutor = Usuario.novo("autor-dois@condominio.com", "Autor Dois", Perfil.SINDICO);

    // Revisão 1: criação, feita pelo primeiro autor.
    Long id =
        transacao.execute(status -> {
          usuarioAtual.definir(primeiroAutor);
          Usuario alvo =
              usuarios.saveAndFlush(
                  Usuario.novo("alvo@condominio.com", "Nome Original", Perfil.LANCADOR));
          assertThat(alvo.getCriadoPor()).isEqualTo("autor-um@condominio.com");
          return alvo.getId();
        });

    // Revisão 2: alteração do nome, feita pelo segundo autor.
    transacao.executeWithoutResult(status -> {
      usuarioAtual.definir(segundoAutor);
      Usuario alvo = usuarios.findById(id).orElseThrow();
      alvo.alterarNome("Nome Alterado");
    });

    // Leitura do histórico, em transação própria.
    transacao.executeWithoutResult(status -> {
      var leitor = AuditReaderFactory.get(em);
      List<Number> revisoes = leitor.getRevisions(Usuario.class, id);

      assertThat(revisoes).hasSize(2);
      RevisaoAuditoria primeira = leitor.findRevision(RevisaoAuditoria.class, revisoes.get(0));
      RevisaoAuditoria segunda = leitor.findRevision(RevisaoAuditoria.class, revisoes.get(1));
      assertThat(primeira.getEmail()).isEqualTo("autor-um@condominio.com");
      assertThat(segunda.getEmail()).isEqualTo("autor-dois@condominio.com");
      assertThat(primeira.getRevtstmp()).isLessThanOrEqualTo(segunda.getRevtstmp());

      assertThat(leitor.find(Usuario.class, id, revisoes.get(0)).getNome())
          .isEqualTo("Nome Original");
      assertThat(leitor.find(Usuario.class, id, revisoes.get(1)).getNome())
          .isEqualTo("Nome Alterado");
    });
  }
}
