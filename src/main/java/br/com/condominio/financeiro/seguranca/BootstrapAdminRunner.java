package br.com.condominio.financeiro.seguranca;

import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cria o usuário administrador inicial a partir das variáveis de ambiente {@code APP_ADMIN_EMAIL} e
 * {@code APP_ADMIN_SENHA}, caso ainda não exista (FIN-074). Nunca registra a senha em logs.
 */
@Component
@Profile("!carga")
public class BootstrapAdminRunner implements ApplicationRunner {

  private static final Logger log = LoggerFactory.getLogger(BootstrapAdminRunner.class);

  private final UsuarioRepository usuarios;
  private final PasswordEncoder passwordEncoder;
  private final String adminEmail;
  private final String adminSenha;
  private final String adminNome;

  public BootstrapAdminRunner(
      UsuarioRepository usuarios,
      PasswordEncoder passwordEncoder,
      @Value("${app.admin.email:}") String adminEmail,
      @Value("${app.admin.senha:}") String adminSenha,
      @Value("${app.admin.nome:Administrador}") String adminNome) {
    this.usuarios = usuarios;
    this.passwordEncoder = passwordEncoder;
    this.adminEmail = adminEmail;
    this.adminSenha = adminSenha;
    this.adminNome = adminNome;
  }

  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    if (adminEmail == null || adminEmail.isBlank()) {
      return;
    }
    String email = adminEmail.trim().toLowerCase(Locale.ROOT);
    if (usuarios.existsByEmail(email)) {
      return;
    }
    String nome = adminNome == null || adminNome.isBlank() ? "Administrador" : adminNome.trim();
    Usuario admin = Usuario.novo(email, nome, Perfil.ADMIN);
    if (adminSenha != null && !adminSenha.isBlank()) {
      admin.definirSenhaHash(passwordEncoder.encode(adminSenha));
    }
    usuarios.save(admin);
    log.info("Usuário administrador inicial criado (perfil ADMIN).");
  }
}
