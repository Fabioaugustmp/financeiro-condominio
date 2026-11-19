# Financeiro do Condomínio

Sistema web de controle de despesas, aprovação, conciliação bancária e prestação de contas de um condomínio residencial em Goiânia com mais de 300 unidades. Substitui o controle por formulário e planilha, que acumulou erros (ver `docs/ACHADOS.md`). O sistema tem base própria, mas a planilha FinRPP continua recebendo uma cópia de tudo o que for lançado (ver `docs/ESPELHO_PLANILHA.md`).

Leia antes de começar, nesta ordem:

1. `docs/PLANO.md`: fases e critério de pronto de cada fase.
2. `docs/BACKLOG.md`: todas as tasks, com critério de aceite e dependências. É a fonte do trabalho.
3. `docs/ESPECIFICACAO.md`: perfis, modelo de dados, regras de negócio e telas.
4. `docs/ESPELHO_PLANILHA.md`: regras para refletir os registros na planilha FinRPP.
5. `docs/ARQUITETURA.md`: estrutura do código, camadas, segurança, banco e testes.
6. `docs/ACHADOS.md`: erros reais encontrados na planilha. Cada um vira um teste.
7. `docs/design/DESIGN.md`: regras visuais. Leia antes de criar qualquer tela.

## O que o sistema faz e o que não faz

Faz: cadastros (fornecedores, contratos, categorias, orçamento, alçadas, usuários, contas), lançamento de despesas com comprovante, aprovação por alçada com segregação de funções, pagamento, importação de extrato OFX, conciliação, fechamento mensal, trilha de auditoria e painel público de transparência para moradores.

Não faz: cobrança dos moradores (é feita por uma garantidora de crédito, que repassa um valor por mês), emissão de boleto, folha de pagamento, contabilidade formal. O repasse da garantidora entra como uma Entrada.

## Stack (obrigatória)

- **Java 25 LTS** (toolchain do Gradle).
- **Spring Boot 4**, na versão GA mais recente no início do projeto (em novembro de 2026: linha 4.1; se a 4.2 já tiver versão final, use a 4.2). Nunca milestone, RC ou snapshot. Registre a versão no README.
- **Gradle** com wrapper (`gradlew`), na versão 9 mais recente, build em **Kotlin DSL** (`build.gradle.kts`) e versões centralizadas em `gradle/libs.versions.toml`. Um único módulo. Sem Maven.
- Leve: nada de Lombok, MapStruct ou bibliotecas que o Spring já resolve. Toda dependência nova precisa de justificativa no commit. Use os starters modulares do Boot 4 (por exemplo `spring-boot-starter-webmvc` e `spring-boot-starter-flyway`; confira os nomes na documentação da versão escolhida).
- Spring MVC + **Thymeleaf** para todas as telas, inclusive os cadastros. HTMX para interações parciais (filtros, aprovação, upload). Tailwind CSS compilado no build pelo Tailwind CLI standalone, chamado por uma task do Gradle, sem exigir Node na máquina. Sem SPA, sem React, sem framework de front-end separado.
- Spring Data JPA com Hibernate. PostgreSQL 16. **Flyway** para todas as mudanças de banco.
- **Hibernate Envers** para o histórico de alterações das entidades de negócio.
- Spring Security com login **OAuth2 Google**, restrito aos e-mails cadastrados em Usuários, **só na fase 7**. Até lá, não adicione Spring Security ao projeto: quem está usando o sistema vem da interface `UsuarioAtual` (seletor provisório, FIN-009) e as permissões por perfil são verificadas nos serviços (FIN-010).
- Bean Validation (Jakarta Validation) para validações de campo; regras de negócio na camada de serviço.
- Leitura de OFX: parser próprio, pequeno e testado (formatos SGML e XML), seguindo a lógica de `docs/referencia_importador_ofx.gs`.
- Valores monetários sempre `BigDecimal` com escala 2 e `RoundingMode.HALF_EVEN`. Nunca `double` nem `float`.
- Testes: JUnit 5, AssertJ, Mockito, Spring Boot Test e **Testcontainers** (PostgreSQL real nos testes de integração). Cobertura com JaCoCo.
- Formatação: Spotless com google-java-format, verificado no build.
- **Tudo roda em Docker, desde a primeira task.** Na máquina do desenvolvedor (Windows) só existem Docker Desktop e Git: **não instale nem use Java ou Gradle no Windows**. Aplicação, build, testes, Tailwind, PostgreSQL e Mailpit rodam em contêineres definidos em `compose.yaml` e no `Dockerfile` do projeto.
- Comandos do dia a dia pelo script `.\dev.ps1` (PowerShell), que só chama `docker compose`: `up`, `down`, `logs`, `build`, `test`, `format`, `gradle <args>`, `psql`. Quando for executar Gradle, use sempre `.\dev.ps1 gradle ...` ou `docker compose run --rm ferramentas ./gradlew ...`, nunca `.\gradlew` direto no Windows.
- Visual: siga `docs/design/DESIGN.md`. As telas do Stitch, quando existirem, ficam em `docs/design/telas/` (HTML exportado). Converta-as em templates e fragmentos Thymeleaf reutilizáveis, sem copiar estilos soltos. Se um HTML do Stitch contrariar o DESIGN.md, o DESIGN.md vence.

Não troque nenhum item desta lista sem me perguntar.

## Como trabalhar

- Siga as fases do `docs/PLANO.md` em ordem e as tasks do `docs/BACKLOG.md` respeitando as dependências.
- Ao iniciar uma fase, liste as tasks dela, diga em que ordem vai fazer e espere minha confirmação antes de programar.
- Uma task por vez. Ao terminar, mostre o que mudou e como conferir o critério de aceite. Marque a task como concluída no `BACKLOG.md` (troque `[ ]` por `[x]`).
- Toda regra de negócio tem teste automatizado. Os casos de `docs/ACHADOS.md` são dados desses testes.
- Regras de negócio ficam nos serviços, nunca em controllers, templates ou entidades. Controllers recebem a requisição, chamam um serviço e escolhem a tela.
- Um commit por task, mensagem em português no imperativo com o ID: "FIN-031 Adiciona validação de duplicidade de NF".
- Antes de cada commit: `.\dev.ps1 build` passando (testes, Spotless, JaCoCo). Não faça commit com teste falhando.
- Migrações Flyway nunca são editadas depois de aplicadas. Correção é uma nova migração.
- Nunca apague registros de negócio. Cancelamento é mudança de status com motivo.
- Não invente dados. CNPJs ausentes ficam vazios e aparecem como pendência no cadastro.
- Se uma regra parecer contraditória ou incompleta, pare e pergunte. Não decida sozinho.

## Espelho na planilha FinRPP

Leia `docs/ESPELHO_PLANILHA.md` antes de qualquer task do épico ESPELHO. Resumo do que não pode falhar:

- A base do sistema é a fonte da verdade; a planilha é só saída. Nunca leia a planilha para mudar a base (exceto na carga).
- Toda mudança de negócio que tem aba na planilha grava um evento em `espelho_evento` **na mesma transação**. Nenhum serviço chama a API do Google diretamente; só o enviador do espelho.
- Na planilha: nunca apagar, inserir ou reordenar linhas; nunca escrever fora das colunas de dados; nunca tocar nas abas Dash e Despesas antigo; nunca usar `values.append`.
- Desenvolvimento e testes usam sempre uma **cópia** da planilha ou um servidor falso. A planilha real só recebe escrita depois do FIN-090.

## Convenções

- Código em português, sem acentos, no padrão Java: classes `Despesa`, `AprovacaoService`; métodos `aprovarDespesa`; tabelas e colunas em snake_case (`despesa`, `valor_liquido`).
- Textos de tela, mensagens de erro e e-mails em português do Brasil, com acentos, seguindo a seção Texto do DESIGN.md.
- Dinheiro: coluna `NUMERIC(14,2)`. Exibição `R$ 1.234,56` com `Locale` pt-BR.
- Datas: `LocalDate` e `OffsetDateTime`, fuso `America/Sao_Paulo`. Exibir `dd/MM/yyyy`.
- Competência: `LocalDate` sempre no dia 1. Exibir `MM/yyyy`.
- Enums gravados como texto (`@Enumerated(EnumType.STRING)`).

## Dados de carga

A pasta `dados/` tem a planilha original (`planilha_original_FinRPP.pdf`), a planilha já normalizada (`planilha_migrada.xlsx`) e CSVs prontos para carga, em UTF-8. A carga roda pelo perfil Spring `carga` e também por uma tela de administração restrita ao FINANCEIRO (épico CARGA do backlog). Os lançamentos migrados entram com status `MIGRADA`, sem aprovação, com o texto de `achados_migracao` preservado.

## Segurança e dados pessoais

- Login, SSO, proteção de rotas, CSRF, URL assinada e endurecimento ficam para a fase 7 (FIN-074 a FIN-079). Não antecipe essas tasks, mas também não escreva código que as dificulte: nada de ler o usuário direto da sessão fora de `UsuarioAtual`.
- Antes da fase 7 concluída, o sistema não pode ser publicado nem exposto na internet.

- Valem desde já: o painel público nunca mostra nome de morador, unidade, CPF, dados bancários nem o campo de achados.
- Comprovantes ficam em armazenamento privado. Na fase 7, o painel público passa a mostrá-los por link assinado com validade curta, e só de meses assinados.
- Segredos (Google OAuth, banco, e-mail, armazenamento) só em variáveis de ambiente, nunca no repositório. Mantenha `.env.example` e `application-local.yml.example`.
- CSRF em todos os formulários, inclusive HTMX, entra no FIN-077.
