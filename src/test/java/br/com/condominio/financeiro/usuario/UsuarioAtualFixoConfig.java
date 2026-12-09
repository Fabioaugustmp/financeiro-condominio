package br.com.condominio.financeiro.usuario;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import br.com.condominio.financeiro.seguranca.UsuarioAutenticado;
import java.util.List;
import java.util.Set;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Configuração exclusiva de testes de negócio que usam {@link UsuarioAtualFixo}: injeta o bean fixo
 * e sincroniza automaticamente o {@code SecurityContext} e o token CSRF no {@code MockMvc},
 * mantendo a cadeia real do Spring Security ativa sem alterar regras dos testes existentes
 * (FIN-075). Testes dedicados de segurança (CSRF, login, rotas) não importam esta classe.
 */
@TestConfiguration(proxyBeanMethods = false)
public class UsuarioAtualFixoConfig {

  private static final Set<String> METODOS_MUTAVEIS = Set.of("POST", "PUT", "PATCH", "DELETE");

  @Bean
  @Primary
  UsuarioAtualFixo usuarioAtualFixo() {
    return new UsuarioAtualFixo();
  }

  @Bean
  MockMvcBuilderCustomizer sincronizarUsuarioFixoNoMockMvc(UsuarioAtualFixo usuarioAtualFixo) {
    RequestPostProcessor sincronizador =
        request -> {
          usuarioAtualFixo
              .atual()
              .ifPresent(u -> {
                var auth =
                    UsernamePasswordAuthenticationToken.authenticated(
                        new UsuarioAutenticado(u),
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_" + u.getPerfil().name())));
                authentication(auth).postProcessRequest(request);
              });
          if (METODOS_MUTAVEIS.contains(request.getMethod())) {
            csrf().postProcessRequest(request);
          }
          return request;
        };
    return builder -> builder.defaultRequest(get("/").with(sincronizador));
  }
}
