package br.com.condominio.financeiro.usuario;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

  Optional<Usuario> findByEmail(String email);

  List<Usuario> findByAtivoTrueOrderByNomeAsc();

  List<Usuario> findByPerfilAndAtivoTrueOrderByNomeAsc(Perfil perfil);

  List<Usuario> findByPerfilInAndAtivoTrueOrderByNomeAsc(Collection<Perfil> perfis);

  List<Usuario> findAllByOrderByNomeAsc();

  long countByPerfilAndAtivoTrue(Perfil perfil);

  boolean existsByEmail(String email);

  boolean existsByEmailAndIdNot(String email, Long id);
}
