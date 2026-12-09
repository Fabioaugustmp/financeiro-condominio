package br.com.condominio.financeiro.usuario;

import java.util.List;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Um usuário de exemplo por perfil, só no perfil local e só se a tabela estiver vazia. Os e-mails
 * são fictícios (domínio exemplo.local) e recebem senha padrão local ({@code admin123}) para testar
 * o login por senha e o seletor provisório.
 */
@Component
@Profile("local")
class DadosExemploUsuarios implements ApplicationRunner {

  private final UsuarioRepository usuarios;
  private final PasswordEncoder passwordEncoder;

  DadosExemploUsuarios(UsuarioRepository usuarios, PasswordEncoder passwordEncoder) {
    this.usuarios = usuarios;
    this.passwordEncoder = passwordEncoder;
  }

  @Override
  public void run(ApplicationArguments args) {
    if (usuarios.count() > 0) {
      return;
    }
    String hashDev = passwordEncoder.encode("admin123");
    List<Usuario> exemplos =
        List.of(
            Usuario.novo("admin@exemplo.local", "Administrador (exemplo)", Perfil.ADMIN),
            Usuario.novo("lancador@exemplo.local", "Lançador (exemplo)", Perfil.LANCADOR),
            Usuario.novo("financeiro@exemplo.local", "Financeiro (exemplo)", Perfil.FINANCEIRO),
            Usuario.novo("sindico@exemplo.local", "Síndico (exemplo)", Perfil.SINDICO),
            Usuario.novo("revisor@exemplo.local", "Revisor (exemplo)", Perfil.REVISOR));
    exemplos.forEach(u -> u.definirSenhaHash(hashDev));
    usuarios.saveAll(exemplos);
  }
}
