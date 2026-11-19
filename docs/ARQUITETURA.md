# Arquitetura

Monólito Spring Boot com telas Thymeleaf renderizadas no servidor. Um único módulo Gradle (Kotlin DSL), organizado por domínio, com regras de negócio concentradas nos serviços.

## 1. Estrutura de pacotes

Pacote raiz: `br.com.condominio.financeiro`.

```
financeiro/
  FinanceiroApplication.java
  config/            Security, Web (formatadores pt-BR, HTMX), Envers, Clock, Armazenamento
  comum/             BaseEntity, Dinheiro (formatação), Competencia, exceções, paginação
  usuario/           Usuario, Perfil, UsuarioRepository, UsuarioService, controller e telas
  cadastro/
    fornecedor/      Fornecedor, validação CNPJ/CPF, service, controller, templates
    categoria/
    contrato/
    orcamento/
    alcada/
    conta/
  despesa/           Despesa, Comprovante, StatusDespesa, DespesaService, regras (pacote regras/)
  aprovacao/         Aprovacao, AprovacaoService
  alerta/            Alerta, RegraAlerta (interface), uma classe por regra A01..A10, AlertaService
  entrada/           Entrada, TransferenciaInterna, services
  extrato/           LancamentoExtrato, OfxParser, ImportacaoExtratoService, ConciliacaoService
  fechamento/        Fechamento, FechamentoService (checklist), assinatura
  relatorio/         consultas de leitura (DTOs, projeções), exportação CSV e PDF
  painel/            PainelGestaoController, PainelPublicoController (sem login)
  espelho/          EspelhoEvento (outbox), ContratoPlanilha, FormatadorEspelho, EnviadorEspelho, ConferenciaPlanilha, cliente Sheets/Drive
  notificacao/       EmailService, templates de e-mail, agendamentos (@Scheduled)
  armazenamento/     ArmazenamentoArquivos (interface), LocalArmazenamento, S3Armazenamento
  carga/             importadores dos CSVs, perfil "carga"
```

Cada pacote de domínio contém: entidade(s), repository, service, controller, DTOs de formulário e os templates correspondentes em `src/main/resources/templates/<dominio>/`.

## 2. Camadas e responsabilidades

| Camada | Pode | Não pode |
| --- | --- | --- |
| Controller | Receber formulário, chamar service, escolher template ou fragmento HTMX, adicionar mensagens | Ter regra de negócio, acessar repository |
| Service | Regras de negócio, transações (`@Transactional`), permissão por perfil (`VerificadorPerfil`; `@PreAuthorize` na fase 7), disparar alertas e e-mails | Montar HTML |
| Regra (`RegraBloqueio`, `RegraAlerta`) | Avaliar uma despesa e devolver violações ou alertas | Gravar no banco |
| Repository | Consultas JPA e projeções de leitura | Regra de negócio |
| Template Thymeleaf | Exibir dados, fragmentos reutilizáveis | Calcular valores de negócio |

Regras de bloqueio (B01–B11) e de alerta (A01–A10) são implementadas como classes pequenas, uma por regra, registradas como beans e executadas em sequência por `ValidadorDespesa` e `AlertaService`. Cada uma tem seu teste unitário.

## 3. Banco de dados

- PostgreSQL 16. Flyway em `src/main/resources/db/migration`, nomes `V001__cria_usuario.sql`, `V002__cria_cadastros.sql`…
- Chaves primárias `BIGINT` gerado por sequence. A despesa tem também um `codigo` legível (`D0001`) gerado por sequence própria.
- Restrições no banco, além das validações em Java:
  - `UNIQUE (fornecedor_id, nf_numero, parcela, competencia) WHERE status <> 'CANCELADA' AND nf_numero IS NOT NULL` (B04).
  - `UNIQUE (conta_id, fitid)` em `lancamento_extrato`.
  - `CHECK (valor_liquido > 0)`, `CHECK (parcela BETWEEN 1 AND total_parcelas)`.
  - Tabela `aprovacao` sem UPDATE nem DELETE: permissão revogada para o usuário da aplicação via migração (`REVOKE UPDATE, DELETE`).
- Envers: tabelas `_aud` geradas por migração Flyway (não pelo Hibernate). `REVINFO` estendida com o e-mail do usuário.
- Concorrência na aprovação: `@Lock(LockModeType.PESSIMISTIC_WRITE)` ao carregar a despesa dentro da transação de aprovação.

## 4. Segurança

**Até a fase 7:** sem Spring Security. A interface `UsuarioAtual` informa quem está usando o sistema; a implementação provisória `UsuarioAtualSessao` usa um seletor no cabeçalho, sem senha. `VerificadorPerfil` aplica a matriz da ESPECIFICACAO nos serviços. O Envers grava o e-mail vindo de `UsuarioAtual`. O sistema roda só localmente.

**Na fase 7 (FIN-074 a FIN-079):**

- Login exclusivamente por OAuth2 Google (`spring-boot-starter-oauth2-client`). Após o login, um `OAuth2UserService` customizado busca o e-mail em `usuario`; e-mail inexistente ou inativo é recusado com tela explicando que o acesso precisa ser liberado pelo responsável financeiro.
- Papéis: `ROLE_LANCADOR`, `ROLE_FINANCEIRO`, `ROLE_SINDICO`, `ROLE_REVISOR`.
- Rotas públicas: `/transparencia/**`, `/css/**`, `/js/**`, `/img/**`, página de login. Todo o resto exige login.
- Regras de segregação (quem lançou não aprova etc.) são verificadas no service, não só na tela.
- CSRF habilitado. HTMX envia o token via meta tag e `hx-headers`.
- Cabeçalhos de segurança padrão do Spring Security; sessão com cookie `Secure`, `HttpOnly`, `SameSite=Lax` em produção.
- Usuário inicial (FINANCEIRO) criado pela variável `APP_ADMIN_EMAIL` na primeira subida.
- `UsuarioAtualSeguranca` substitui a implementação provisória; o seletor fica restrito ao perfil `local`.

## 5. Arquivos (comprovantes)

- Interface `ArmazenamentoArquivos` com `salvar`, `abrir`, `urlAssinada(validade)` (este último na fase 7).
- Desenvolvimento: `LocalArmazenamento` em uma pasta configurável fora do repositório.
- Produção: implementação compatível com S3 (qualquer provedor S3-compatível), bucket privado.
- No upload: limite de 10 MB por arquivo; tipos aceitos PDF, JPG, PNG, HEIC; cálculo de SHA-256; nome interno gerado, nome original guardado.
- Comprovantes migrados guardam só `url_externa` (links do Google Drive).

## 6. Telas e front-end

- Layout base `layout.html` (Thymeleaf Layout Dialect) com navegação lateral no computador e inferior no celular.
- Fragmentos em `templates/fragmentos/`: tabela, linha de despesa, faixa de alerta, badge de status, campo de formulário, paginação, número de painel, lista de comprovantes, botões.
- HTMX para: filtros sem recarregar, aprovar e recusar na ficha, upload de comprovante, conciliação manual.
- Tailwind configurado com os tokens do DESIGN.md (cores, fonte, raios). Classes utilitárias só por meio dos fragmentos, para manter consistência.
- Formatação de dinheiro e datas por `Formatter` registrados no `WebMvcConfigurer` e por um bean `#fmt` exposto aos templates.

## 7. Tarefas agendadas e e-mail

- `@EnableScheduling`; agendamentos em `notificacao/Agendamentos.java`, com horários configuráveis:
  - diário 8h: lembrete A09 (aprovadas sem pagamento há mais de 5 dias);
  - dia 5, 9h: lembrete de fechamento;
  - opcional: varredura de alertas atrasados.
- E-mail com Spring Mail e templates Thymeleaf de texto simples. Em desenvolvimento, Mailpit (porta 8025 para ver os e-mails).
- Envio após o commit da transação (`@TransactionalEventListener(phase = AFTER_COMMIT)`), para não mandar e-mail de algo que falhou.

## 8. Perfis de configuração

| Perfil | Uso |
| --- | --- |
| `local` | Desenvolvimento, dentro do contêiner `app`: PostgreSQL e Mailpit do compose, armazenamento local em volume |
| `test` | Testes: Testcontainers, e-mail falso, relógio fixo |
| `carga` | Roda os importadores de `dados/` na inicialização e encerra |
| `prod` | Produção: variáveis de ambiente, S3, SMTP real, logs em JSON |

Use um bean `Clock` em todo cálculo de data, para que os testes fixem a data de hoje.

## 9. Testes

| Tipo | Ferramenta | Cobre |
| --- | --- | --- |
| Unitário | JUnit 5, AssertJ | Cada regra B01–B11 e A01–A10, OfxParser, cálculo de alçada, formatação |
| Serviço com banco | `@SpringBootTest` + Testcontainers | Fluxos de lançamento, aprovação, conciliação, fechamento, carga |
| Web | `@WebMvcTest` | Telas principais, painel público sem dados pessoais |
| Permissão | JUnit 5 com `UsuarioAtualFixo` | Matriz perfil × ação nos serviços |
| Segurança (fase 7) | `spring-security-test` | Acesso por perfil a cada rota, CSRF, URL assinada |
| Concorrência | Testcontainers com duas threads | Duas aprovações simultâneas na mesma despesa |

Meta de cobertura: 80% de linhas nos pacotes de serviço e regras (JaCoCo falha o build abaixo disso). Os IDs de `docs/ACHADOS.md` aparecem nos nomes dos testes que os reproduzem.

## 10. Espelho na planilha

Detalhes em `docs/ESPELHO_PLANILHA.md`. Desenho: serviços de negócio gravam `EspelhoEvento` na mesma transação (outbox); o `EnviadorEspelho` (`@Scheduled`, um evento por vez) é o único componente que chama o Google. Identidade da linha por developer metadata `fin_id`. Testes com servidor HTTP falso; teste manual opcional (tag `planilha-real`) contra uma cópia da planilha, nunca contra a planilha real.

## 11. Entrega

- Imagem do alvo `prod` do `Dockerfile` multi-stage, o mesmo arquivo usado no desenvolvimento desde a FIN-002. Desenvolvimento, testes e produção rodam em contêineres; nada depende de Java instalado na máquina.
- Produção: PostgreSQL gerenciado com backup diário, bucket S3-compatível privado, HTTPS, variáveis de ambiente documentadas no README.
- Logs sem dados pessoais (sem CPF, sem dados bancários).
