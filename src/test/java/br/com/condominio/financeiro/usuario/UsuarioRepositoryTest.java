package br.com.condominio.financeiro.usuario;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.condominio.financeiro.IntegracaoTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class UsuarioRepositoryTest extends IntegracaoTest {

  @Autowired UsuarioRepository usuarios;
  @Autowired JdbcTemplate jdbc;

  @Test
  void emailEGravadoEmMinusculasEBuscaPeloMesmo() {
    usuarios.saveAndFlush(
        Usuario.novo("  Maria.Silva@Condominio.COM ", "Maria", Perfil.FINANCEIRO));

    var encontrado = usuarios.findByEmail("maria.silva@condominio.com");

    assertThat(encontrado).isPresent();
    assertThat(encontrado.get().getEmail()).isEqualTo("maria.silva@condominio.com");
  }

  @Test
  void emailDuplicadoIgnorandoMaiusculasEhRecusado() {
    usuarios.saveAndFlush(Usuario.novo("ana@condominio.com", "Ana", Perfil.SINDICO));

    assertThatThrownBy(() ->
            usuarios.saveAndFlush(Usuario.novo("ANA@condominio.com", "Ana 2", Perfil.SINDICO)))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void perfilEGravadoComoTextoEUsuarioNovoComecaAtivo() {
    Usuario revisor =
        usuarios.saveAndFlush(Usuario.novo("rev@condominio.com", "Rev", Perfil.REVISOR));

    String perfilNoBanco =
        jdbc.queryForObject(
            "select perfil from usuario where id = ?", String.class, revisor.getId());
    assertThat(perfilNoBanco).isEqualTo("REVISOR");
    assertThat(revisor.isAtivo()).isTrue();
    assertThat(revisor.getId()).isNotNull();
  }
}
