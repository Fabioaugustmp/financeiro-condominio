# Revisão de segurança — OWASP Top 10 (FIN-079)

Revisão aplicada ao final da Fase 7 (`FIN-074` a `FIN-079`), antes de qualquer exposição do sistema em ambiente de produção.

| Categoria OWASP Top 10 (2021) | Medidas implementadas | Verificação |
| --- | --- | --- |
| **A01 — Quebra de controle de acesso** | `SecurityFilterChain` com mapa explícito por rota, `@EnableMethodSecurity` / `@PreAuthorize`, `VerificadorPerfil.exigirAcao(...)` nos serviços, segregação de funções (`ADMIN` não aprova despesas nem assina fechamento), `/comprovantes/{id}` autenticado e comprovantes públicos só via URL assinada HMAC-SHA256 de validade curta (15 min) para meses assinados. | `SegurancaFase7WebTest` (matriz perfil × rota + URL assinada válida/expirada/adulterada/mês não assinado) e `PermissoesPorPerfilTest`. |
| **A02 — Falhas criptográficas** | Senhas armazenadas exclusivamente como hash `BCrypt` (`PasswordEncoder`), campo `senha_hash` marcado `@NotAudited` (nunca vai para `usuario_aud`). URLs assinadas com `HMAC-SHA256` e comparação em tempo constante (`MessageDigest.isEqual`). Cookies de sessão `HttpOnly`, `SameSite=Lax` e `Secure` em `prod`. | `SegurancaUnitTest`, `application.properties`, `application-prod.properties`. |
| **A03 — Injeção** | Todas as consultas via Spring Data JPA / JPQL parametrizado; Thymeleaf escapa HTML por padrão; validação de chaves de arquivo por regex estrito (`[0-9a-f]{64}\.(pdf\|jpg\|png\|heic)`) contra path traversal. | `LocalArmazenamentoTest`, `Fase6WebTest`. |
| **A04 — Design inseguro** | Segregação de funções na camada de serviço com lock pessimista (`PESSIMISTIC_WRITE`), aprovações somente inserção (`REVOKE UPDATE, DELETE`), bloqueio de mês fechado (B09), proteção contra desativação do último `FINANCEIRO` e do último `ADMIN`. | `AprovacaoServiceTest`, `CadastroUsuarioServiceTest`, `BloqueioMesFechadoTest`. |
| **A05 — Configuração incorreta** | Cabeçalhos HTTP (`X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: strict-origin-when-cross-origin`, `Content-Security-Policy`, `Permissions-Policy`). Em `prod`: stacktraces/mensagens ocultos, `/escolher-usuario` inexistente (`@Profile("local")`), Actuator expõe apenas `/actuator/health`. | `SegurancaFase7WebTest` (cabeçalhos e ausência de `/escolher-usuario`), `application-prod.properties`. |
| **A06 — Componentes vulneráveis** | Stack enxuta em Java 25 LTS, Spring Boot 4.1.2 (versão GA), catálogo centralizado em `gradle/libs.versions.toml` sem dependências desnecessárias. | `build.gradle.kts`, `gradle/libs.versions.toml`. |
| **A07 — Falhas de identificação e autenticação** | Login via Spring Security (`formLogin` BCrypt + Google OAuth2 opcional restrito a e-mails cadastrados e ativos), sessão expira em 8h, logout invalida sessão e remove `JSESSIONID`, senha mínima de 8 caracteres. | `SegurancaFase7WebTest`, `SegurancaUnitTest`. |
| **A08 — Falhas de integridade de software e dados** | CSRF habilitado globalmente (formulários Thymeleaf `th:action` + header `X-CSRF-TOKEN` automático em requisições HTMX via `htmx:configRequest`). Upload de comprovantes valida magic bytes + limite 10 MB + SHA-256. | `SegurancaFase7WebTest` (POST sem token = 403; com token/header = sucesso). |
| **A09 — Falhas de log e monitoramento** | Hibernate Envers registra autor/revisão de alterações de negócio; `BootstrapAdminRunner` nunca registra senhas ou e-mails em log; logs não exibem CPF, dados bancários ou tokens. | Revisão de `BootstrapAdminRunner`, `SegurancaConfig`, `TransparenciaService`. |
| **A10 — SSRF** | Nenhum endpoint aceita URL arbitrária para busca server-side; integração Google Sheets/Drive fala exclusivamente com endpoints fixos da API do Google. | `ClienteGoogleEspelhoTest`. |

## Auditoria de segredos no repositório

- [x] `.env` fora do Git (`.gitignore`).
- [x] `.env.example` contém apenas nomes de variáveis sem segredos reais.
- [x] Verificação do histórico Git (`git log -p`) confirmando ausência de senhas de produção, chaves OAuth, tokens Google ou segredos HMAC.
