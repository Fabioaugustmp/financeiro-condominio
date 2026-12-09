package br.com.condominio.financeiro.seguranca;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.condominio.financeiro.IntegracaoTest;
import br.com.condominio.financeiro.armazenamento.ArmazenamentoArquivos;
import br.com.condominio.financeiro.armazenamento.ArquivoArmazenado;
import br.com.condominio.financeiro.armazenamento.ArquivoEnviado;
import br.com.condominio.financeiro.armazenamento.AssinadorUrlArquivo;
import br.com.condominio.financeiro.cadastro.alcada.Alcada;
import br.com.condominio.financeiro.cadastro.alcada.AlcadaRepository;
import br.com.condominio.financeiro.cadastro.categoria.Categoria;
import br.com.condominio.financeiro.cadastro.categoria.CategoriaRepository;
import br.com.condominio.financeiro.cadastro.categoria.GrupoCategoria;
import br.com.condominio.financeiro.cadastro.conta.Conta;
import br.com.condominio.financeiro.cadastro.conta.ContaDados;
import br.com.condominio.financeiro.cadastro.conta.ContaRepository;
import br.com.condominio.financeiro.cadastro.conta.TipoConta;
import br.com.condominio.financeiro.cadastro.fornecedor.Fornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorDados;
import br.com.condominio.financeiro.cadastro.fornecedor.FornecedorRepository;
import br.com.condominio.financeiro.cadastro.fornecedor.SituacaoFornecedor;
import br.com.condominio.financeiro.cadastro.fornecedor.TipoFornecedor;
import br.com.condominio.financeiro.despesa.Comprovante;
import br.com.condominio.financeiro.despesa.ComprovanteRepository;
import br.com.condominio.financeiro.despesa.Despesa;
import br.com.condominio.financeiro.despesa.DespesaDados;
import br.com.condominio.financeiro.despesa.DespesaRepository;
import br.com.condominio.financeiro.despesa.FormaPagamento;
import br.com.condominio.financeiro.despesa.OrigemRecurso;
import br.com.condominio.financeiro.despesa.TipoComprovante;
import br.com.condominio.financeiro.despesa.TipoGasto;
import br.com.condominio.financeiro.fechamento.Fechamento;
import br.com.condominio.financeiro.fechamento.FechamentoRepository;
import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.Usuario;
import br.com.condominio.financeiro.usuario.UsuarioRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Testes integrados da Fase 7 sem {@code UsuarioAtualFixoConfig}, exercitando a cadeia real do
 * Spring Security: FIN-074 (login senha + Google OAuth2 + ADMIN), FIN-075 (UsuarioAtualSeguranca e
 * ausência de /escolher-usuario fora do perfil local), FIN-076 (matriz perfil × rota), FIN-077
 * (CSRF em formulários e HTMX), FIN-078 (URL assinada de comprovantes) e FIN-079 (cabeçalhos HTTP).
 */
@AutoConfigureMockMvc
@Transactional
class SegurancaFase7WebTest extends IntegracaoTest {

  private static final byte[] PDF_MINIMO =
      "%PDF-1.4\n1 0 obj<<>>endobj\ntrailer<<>>\n%%EOF\n".getBytes(StandardCharsets.US_ASCII);

  @Autowired MockMvc mvc;
  @Autowired UsuarioRepository usuarios;
  @Autowired AlcadaRepository alcadas;
  @Autowired PasswordEncoder passwordEncoder;
  @Autowired CategoriaRepository categorias;
  @Autowired FornecedorRepository fornecedores;
  @Autowired ContaRepository contas;
  @Autowired DespesaRepository despesas;
  @Autowired ComprovanteRepository comprovantes;
  @Autowired FechamentoRepository fechamentos;
  @Autowired ArmazenamentoArquivos armazenamento;
  @Autowired AssinadorUrlArquivo assinador;
  @Autowired Clock clock;

  private Usuario admin;
  private Usuario financeiro;
  private Usuario sindico;
  private Usuario revisor;
  private Usuario lancador;

  @BeforeEach
  void prepararUsuarios() {
    String hash = passwordEncoder.encode("SenhaSegura123");
    admin = salvarComSenha("admin-f7@condominio.com", "Admin F7", Perfil.ADMIN, hash);
    financeiro = salvarComSenha("fin-f7@condominio.com", "Financeiro F7", Perfil.FINANCEIRO, hash);
    sindico = salvarComSenha("sind-f7@condominio.com", "Síndico F7", Perfil.SINDICO, hash);
    revisor = salvarComSenha("rev-f7@condominio.com", "Revisor F7", Perfil.REVISOR, hash);
    lancador = salvarComSenha("lanc-f7@condominio.com", "Lançador F7", Perfil.LANCADOR, hash);
    if (alcadas.count() == 0) {
      alcadas.saveAndFlush(
          Alcada.nova(
              new BigDecimal("2000.00"),
              new BigDecimal("20000.00"),
              LocalDate.of(2025, 1, 1),
              null,
              null));
    }
  }

  private Usuario salvarComSenha(String email, String nome, Perfil perfil, String hash) {
    Usuario u = Usuario.novo(email, nome, perfil);
    u.definirSenhaHash(hash);
    return usuarios.saveAndFlush(u);
  }

  @Test
  void loginPorEmailESenhaOAuth2EAdminGerenciandoUsuariosESegregacao() throws Exception {
    // Login válido por formulário (FIN-074)
    MockHttpSession sessao = new MockHttpSession();
    mvc.perform(
            post("/login")
                .with(csrf())
                .session(sessao)
                .param("email", admin.getEmail())
                .param("senha", "SenhaSegura123"))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/"));

    // Usuário autenticado via SecurityContext aparece no cabeçalho (FIN-075)
    mvc.perform(get("/").session(sessao))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("Admin F7")))
        .andExpect(content().string(containsString("name=\"_csrf\"")))
        .andExpect(content().string(containsString("htmx:configRequest")));

    // ADMIN cria novo usuário com senha (gestão de acessos)
    mvc.perform(
            post("/cadastros/usuarios")
                .with(csrf())
                .session(sessao)
                .param("nome", "Novo Usuário")
                .param("email", "novo-f7@condominio.com")
                .param("perfil", "REVISOR")
                .param("ativo", "true")
                .param("senha", "NovaSenha123"))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/cadastros/usuarios"));

    Usuario criado = usuarios.findByEmail("novo-f7@condominio.com").orElseThrow();
    assertThat(passwordEncoder.matches("NovaSenha123", criado.getSenhaHash())).isTrue();

    // ADMIN altera a própria senha
    mvc.perform(
            post("/minha-senha")
                .with(csrf())
                .session(sessao)
                .param("senhaAtual", "SenhaSegura123")
                .param("novaSenha", "OutraSenha456")
                .param("confirmacao", "OutraSenha456"))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/minha-senha"));

    // Logout invalida sessão
    mvc.perform(post("/logout").with(csrf()).session(sessao))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/login?saiu"));

    // Senha errada falha no login
    mvc.perform(
            post("/login")
                .with(csrf())
                .param("email", financeiro.getEmail())
                .param("senha", "errada"))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/login?erro"));

    // oauth2Login() para usuário ativo funciona com UsuarioAtualSeguranca (FIN-074/075)
    mvc.perform(
            get("/")
                .with(
                    oauth2Login()
                        .authorities(new SimpleGrantedAuthority("ROLE_FINANCEIRO"))
                        .attributes(a -> a.put("email", financeiro.getEmail()))))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("Financeiro F7")));

    // Tela de acesso não liberado responde 403 amigável
    mvc.perform(get("/acesso-nao-liberado"))
        .andExpect(status().isForbidden())
        .andExpect(content().string(containsString("Acesso não liberado")));

    // /escolher-usuario NÃO existe fora do perfil local (FIN-075)
    mvc.perform(get("/escolher-usuario"))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/login"));
    mvc.perform(get("/escolher-usuario").with(user(new UsuarioAutenticado(admin))))
        .andExpect(status().isNotFound());
  }

  @Test
  void csrfBloqueiaPostSemTokenEAtendeHeaderHtmx() throws Exception {
    // POST sem token CSRF -> 403 Forbidden (FIN-077)
    mvc.perform(
            post("/cadastros/usuarios")
                .with(user(new UsuarioAutenticado(admin)))
                .param("nome", "Sem Csrf")
                .param("email", "semcsrf@condominio.com")
                .param("perfil", "REVISOR")
                .param("ativo", "true"))
        .andExpect(status().isForbidden());

    // POST com CSRF no header (simulando HTMX X-CSRF-TOKEN) -> aceito
    mvc.perform(
            post("/cadastros/usuarios")
                .with(user(new UsuarioAutenticado(admin)))
                .with(csrf().asHeader())
                .param("nome", "Com Csrf Header")
                .param("email", "comcsrf@condominio.com")
                .param("perfil", "REVISOR")
                .param("ativo", "true"))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/cadastros/usuarios"));
  }

  @Test
  void comprovantesExigemLoginNaRotaInternaEUrlAssinadaNoPainelPublico() throws Exception {
    Categoria cat =
        categorias.saveAndFlush(Categoria.nova("Água F7", GrupoCategoria.ORDINARIA, false));
    Fornecedor forn =
        fornecedores.saveAndFlush(
            Fornecedor.novo(
                new FornecedorDados(
                    "Saneago F7",
                    null,
                    TipoFornecedor.PJ,
                    cat.getId(),
                    null,
                    SituacaoFornecedor.ATIVO),
                cat,
                SituacaoFornecedor.ATIVO));
    Conta conta =
        contas.saveAndFlush(
            Conta.nova(
                new ContaDados(
                    "Sicoob F7",
                    "Sicoob",
                    "0001",
                    "12345-6",
                    TipoConta.CORRENTE,
                    BigDecimal.ZERO,
                    LocalDate.of(2025, 1, 1))));

    // Despesa de mês assinado (10/2026) e despesa de mês não assinado (09/2026)
    Despesa dAssinada =
        despesas.saveAndFlush(
            Despesa.migrada(
                "D7801",
                LocalDate.of(2026, 10, 10),
                forn,
                cat,
                null,
                conta,
                new DespesaDados(
                    forn.getId(),
                    cat.getId(),
                    null,
                    "Fatura outubro",
                    LocalDate.of(2026, 10, 1),
                    null,
                    null,
                    1,
                    1,
                    LocalDate.of(2026, 10, 10),
                    LocalDate.of(2026, 10, 10),
                    FormaPagamento.BOLETO,
                    conta.getId(),
                    OrigemRecurso.SALDO_EM_CONTA,
                    new BigDecimal("100.00"),
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    TipoGasto.FIXO,
                    null,
                    List.of()),
                new BigDecimal("100.00"),
                null,
                null,
                new BigDecimal("100.00"),
                false));
    ArquivoArmazenado arqOut = armazenamento.salvar(new ArquivoEnviado("nf-out.pdf", PDF_MINIMO));
    Comprovante compOut =
        comprovantes.saveAndFlush(Comprovante.deArquivo(dAssinada, TipoComprovante.NF, arqOut));

    Despesa dNaoAssinada =
        despesas.saveAndFlush(
            Despesa.migrada(
                "D7802",
                LocalDate.of(2026, 9, 10),
                forn,
                cat,
                null,
                conta,
                new DespesaDados(
                    forn.getId(),
                    cat.getId(),
                    null,
                    "Fatura setembro",
                    LocalDate.of(2026, 9, 1),
                    null,
                    null,
                    1,
                    1,
                    LocalDate.of(2026, 9, 10),
                    LocalDate.of(2026, 9, 10),
                    FormaPagamento.BOLETO,
                    conta.getId(),
                    OrigemRecurso.SALDO_EM_CONTA,
                    new BigDecimal("90.00"),
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    TipoGasto.FIXO,
                    null,
                    List.of()),
                new BigDecimal("90.00"),
                null,
                null,
                new BigDecimal("90.00"),
                false));
    byte[] pdfSet =
        "%PDF-1.4\n1 0 obj<< /Title (Set) >>endobj\ntrailer<<>>\n%%EOF\n"
            .getBytes(StandardCharsets.US_ASCII);
    ArquivoArmazenado arqSet = armazenamento.salvar(new ArquivoEnviado("nf-set.pdf", pdfSet));
    comprovantes.saveAndFlush(Comprovante.deArquivo(dNaoAssinada, TipoComprovante.NF, arqSet));

    Fechamento fechOut =
        Fechamento.fechar(
            LocalDate.of(2026, 10, 1),
            financeiro,
            OffsetDateTime.of(2026, 11, 5, 10, 0, 0, 0, ZoneOffset.UTC),
            "[]",
            null);
    fechOut.assinar(revisor, OffsetDateTime.of(2026, 11, 6, 10, 0, 0, 0, ZoneOffset.UTC), null);
    fechamentos.saveAndFlush(fechOut);

    // /comprovantes/{id} exige login (302 -> /login sem autenticação; 200 autenticado)
    mvc.perform(get("/comprovantes/" + compOut.getId()))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/login"));
    mvc.perform(get("/comprovantes/" + compOut.getId()).with(user(new UsuarioAutenticado(revisor))))
        .andExpect(status().isOk())
        .andExpect(header().string("Content-Type", containsString("application/pdf")));

    // URL assinada válida de mês assinado -> 200 sem login
    String urlValida = armazenamento.urlAssinada(arqOut.chave(), Duration.ofMinutes(15));
    mvc.perform(get(urlValida))
        .andExpect(status().isOk())
        .andExpect(header().string("Content-Type", containsString("application/pdf")));

    // URL adulterada -> 403
    mvc.perform(get(urlValida + "adulterada")).andExpect(status().isForbidden());

    // URL expirada -> 403
    long expPassado = clock.instant().minusSeconds(120).getEpochSecond();
    String sigExpirada = assinador.assinar(arqOut.chave(), expPassado);
    mvc.perform(
            get("/transparencia/comprovantes/arquivo")
                .param("chave", arqOut.chave())
                .param("exp", String.valueOf(expPassado))
                .param("sig", sigExpirada))
        .andExpect(status().isForbidden());

    // URL assinada para comprovante de mês NÃO assinado -> 404
    String urlMesNaoAssinado = armazenamento.urlAssinada(arqSet.chave(), Duration.ofMinutes(15));
    mvc.perform(get(urlMesNaoAssinado)).andExpect(status().isNotFound());
  }

  @Test
  void cabecalhosDeSegurancaHttpEstaoPresentes() throws Exception {
    mvc.perform(get("/login"))
        .andExpect(status().isOk())
        .andExpect(header().string("X-Content-Type-Options", "nosniff"))
        .andExpect(header().string("X-Frame-Options", "DENY"))
        .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
        .andExpect(
            header().string("Content-Security-Policy", containsString("frame-ancestors 'none'")));
  }

  @ParameterizedTest(name = "{0} acessando {1} -> HTTP {2}")
  @MethodSource("matrizPerfilRota")
  void matrizDeAcessoPorRota(Perfil perfil, String rota, int statusEsperado) throws Exception {
    var req = get(rota);
    if (perfil != null) {
      req = req.with(user(new UsuarioAutenticado(usuarioPorPerfil(perfil))));
    }
    mvc.perform(req).andExpect(status().is(statusEsperado));
  }

  private Usuario usuarioPorPerfil(Perfil perfil) {
    return switch (perfil) {
      case LANCADOR -> lancador;
      case FINANCEIRO -> financeiro;
      case SINDICO -> sindico;
      case REVISOR -> revisor;
      case ADMIN -> admin;
    };
  }

  static Stream<Arguments> matrizPerfilRota() {
    return Stream.of(
        // Público sem login
        Arguments.of(null, "/transparencia", 200),
        Arguments.of(null, "/login", 200),
        Arguments.of(null, "/", 302),
        Arguments.of(null, "/despesas", 302),
        // Nova despesa e A pagar: apenas LANCADOR
        Arguments.of(Perfil.LANCADOR, "/despesas/nova", 200),
        Arguments.of(Perfil.FINANCEIRO, "/despesas/nova", 403),
        Arguments.of(Perfil.SINDICO, "/despesas/nova", 403),
        Arguments.of(Perfil.REVISOR, "/despesas/nova", 403),
        Arguments.of(Perfil.ADMIN, "/despesas/nova", 403),
        Arguments.of(Perfil.LANCADOR, "/a-pagar", 200),
        Arguments.of(Perfil.ADMIN, "/a-pagar", 403),
        // A aprovar: FINANCEIRO e SINDICO (ADMIN não aprova!)
        Arguments.of(Perfil.FINANCEIRO, "/a-aprovar", 200),
        Arguments.of(Perfil.SINDICO, "/a-aprovar", 200),
        Arguments.of(Perfil.LANCADOR, "/a-aprovar", 403),
        Arguments.of(Perfil.REVISOR, "/a-aprovar", 403),
        Arguments.of(Perfil.ADMIN, "/a-aprovar", 403),
        // Extrato e conciliação: FINANCEIRO
        Arguments.of(Perfil.FINANCEIRO, "/extrato", 200),
        Arguments.of(Perfil.FINANCEIRO, "/conciliacao", 200),
        Arguments.of(Perfil.SINDICO, "/extrato", 403),
        Arguments.of(Perfil.REVISOR, "/conciliacao", 403),
        Arguments.of(Perfil.ADMIN, "/conciliacao", 403),
        // Fechamento: FINANCEIRO e REVISOR (ADMIN não fecha nem assina!)
        Arguments.of(Perfil.FINANCEIRO, "/fechamento", 200),
        Arguments.of(Perfil.REVISOR, "/fechamento", 200),
        Arguments.of(Perfil.LANCADOR, "/fechamento", 403),
        Arguments.of(Perfil.SINDICO, "/fechamento", 403),
        Arguments.of(Perfil.ADMIN, "/fechamento", 403),
        // Relatórios: FINANCEIRO, SINDICO, REVISOR, ADMIN
        Arguments.of(Perfil.FINANCEIRO, "/relatorios/previsto-realizado", 200),
        Arguments.of(Perfil.SINDICO, "/relatorios/previsto-realizado", 200),
        Arguments.of(Perfil.REVISOR, "/relatorios/previsto-realizado", 200),
        Arguments.of(Perfil.ADMIN, "/relatorios/previsto-realizado", 200),
        Arguments.of(Perfil.LANCADOR, "/relatorios/previsto-realizado", 403),
        // Usuários, Espelho e Carga: FINANCEIRO e ADMIN
        Arguments.of(Perfil.ADMIN, "/cadastros/usuarios", 200),
        Arguments.of(Perfil.FINANCEIRO, "/cadastros/usuarios", 200),
        Arguments.of(Perfil.SINDICO, "/cadastros/usuarios", 403),
        Arguments.of(Perfil.REVISOR, "/cadastros/usuarios", 403),
        Arguments.of(Perfil.LANCADOR, "/cadastros/usuarios", 403),
        Arguments.of(Perfil.ADMIN, "/espelho", 200),
        Arguments.of(Perfil.ADMIN, "/admin/carga", 200),
        Arguments.of(Perfil.SINDICO, "/espelho", 403));
  }
}
