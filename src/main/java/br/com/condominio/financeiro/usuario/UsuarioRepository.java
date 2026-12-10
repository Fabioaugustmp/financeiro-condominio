package br.com.condominio.financeiro.usuario;

import jakarta.persistence.QueryHint;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.hibernate.jpa.HibernateHints;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

public interface UsuarioRepository
    extends JpaRepository<Usuario, Long>, JpaSpecificationExecutor<Usuario> {

  Optional<Usuario> findByEmail(String email);

  /**
   * Busca o usuário logado sem descarregar o contexto de persistência. A auditoria chama esta busca
   * durante o flush; com o flush automático, a consulta disparava outro flush, que chamava a
   * auditoria de novo, até estourar a pilha.
   */
  @Query("select u from Usuario u where u.email = :email")
  @QueryHints(@QueryHint(name = HibernateHints.HINT_FLUSH_MODE, value = "COMMIT"))
  Optional<Usuario> buscarPorEmailSemFlush(@Param("email") String email);

  List<Usuario> findByAtivoTrueOrderByNomeAsc();

  List<Usuario> findByPerfilAndAtivoTrueOrderByNomeAsc(Perfil perfil);

  List<Usuario> findByPerfilInAndAtivoTrueOrderByNomeAsc(Collection<Perfil> perfis);

  List<Usuario> findAllByOrderByNomeAsc();

  long countByPerfilAndAtivoTrue(Perfil perfil);

  boolean existsByEmail(String email);

  boolean existsByEmailAndIdNot(String email, Long id);
}
