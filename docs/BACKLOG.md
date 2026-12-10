# Backlog

Todas as tasks do projeto, agrupadas por fase e épico. Cada task tem ID, tamanho (P até meio dia, M até 2 dias, G até 4 dias), dependências, descrição e critério de aceite. Ao concluir, troque `[ ]` por `[x]`.

Regras de referência (B01–B11, A01–A10) estão em `docs/ESPECIFICACAO.md`, seção 3.

**Decisão de stack:** Java 25, Spring Boot 4 (última versão GA), Gradle 9 com Kotlin DSL e catálogo de versões. Build e execução leves: poucas dependências, threads virtuais, nada que o Spring já resolva.

**Espelho na planilha:** a base do sistema é a fonte da verdade, mas o que for criado ou alterado precisa aparecer na planilha FinRPP. Regras em `docs/ESPELHO_PLANILHA.md`; tasks FIN-081 a FIN-090.

**Ambiente:** tudo roda em Docker desde a FIN-001. A máquina de desenvolvimento só precisa de Docker Desktop (com WSL 2) e Git; Java e Gradle existem apenas dentro dos contêineres.

**Decisão de prioridade:** login, SSO e as demais proteções de segurança ficam para a fase 7. Até lá, o sistema roda só na máquina de desenvolvimento, com um seletor de "usuário em uso" no lugar do login. Nada vai para a internet antes da fase 7 concluída.

---

## Fase 0. Base do projeto

### Épico BASE

- [x] **FIN-001 Criar projeto Spring Boot com Gradle** · P · depende de: nada
  - Gerar pelo Spring Initializr (start.spring.io): Gradle Kotlin DSL, Java 25, Spring Boot 4 na última versão GA. Wrapper Gradle 9 mais recente, atualizado de dentro de um contêiner (`docker run --rm -v ${PWD}:/app -w /app eclipse-temurin:25-jdk ./gradlew wrapper --gradle-version <versão>`).
  - `.gitattributes` com `gradlew`, `*.sh` e `Dockerfile` em `eol=lf`, para o script funcionar dentro do Linux do contêiner.
  - `settings.gradle.kts`, `build.gradle.kts` e `gradle/libs.versions.toml`; nenhuma versão escrita fora do catálogo. Toolchain Java 25.
  - Dependências (starters do Boot 4): webmvc, thymeleaf, layout dialect, validation, data-jpa, flyway (com `flyway-database-postgresql`), postgresql, mail, actuator, Hibernate Envers; testes com o starter de teste, Testcontainers (PostgreSQL) e o suporte `spring-boot-testcontainers`. **Sem** spring-security e oauth2-client nesta fase (entram no FIN-074).
  - Pacote raiz `br.com.condominio.financeiro` e pastas conforme `ARQUITETURA.md`. `.gitignore` com `build/` e `.gradle/`.
  - Aceite: `docker run --rm -v ${PWD}:/app -w /app eclipse-temurin:25-jdk ./gradlew build -x test` passa numa máquina sem Java; README registra as versões de Java, Spring Boot e Gradle usadas.

- [x] **FIN-002 Ambiente completo em Docker** · M · depende de: FIN-001
  - `Dockerfile` multi-stage com alvos `dev` (JDK 25, Gradle via wrapper, DevTools) e `prod` (build + JRE 25 mínima, usuário não root). O alvo `prod` é o mesmo usado na fase 8.
  - `compose.yaml` com os serviços:
    - `app`: alvo `dev`, código montado do Windows, `bootRun` com perfil `local`, porta 8080, recarga automática de templates e classes;
    - `css`: Tailwind em modo observação (`--watch`), escrevendo `app.css` no volume compartilhado;
    - `db`: PostgreSQL 16 com volume nomeado e healthcheck; `app` só sobe depois do banco saudável;
    - `mailpit`: portas 8025 (tela) e 1025 (SMTP);
    - `ferramentas`: mesmo alvo `dev`, para `build`, testes e formatação sob demanda, com o socket do Docker montado para o Testcontainers funcionar dentro do contêiner.
  - Volumes nomeados para o cache do Gradle, os dados do PostgreSQL e o armazenamento local de comprovantes, para não perder nada ao recriar contêineres e não deixar o build lento.
  - `.env.example` com as variáveis; `.env` fora do git. `dev.ps1` com os comandos `up`, `down`, `logs`, `build`, `test`, `format`, `gradle <args>`, `psql`.
  - Aceite: numa máquina só com Docker Desktop e Git, `.\dev.ps1 up` sobe tudo e `http://localhost:8080` responde; alterar um template aparece ao recarregar a página, sem reiniciar; Mailpit em `localhost:8025`; `.\dev.ps1 down` e `up` de novo preservam os dados do banco.

- [x] **FIN-003 Qualidade no build** · P · depende de: FIN-001
  - Plugins Spotless (google-java-format) e `jacoco` do Gradle, com `jacocoTestCoverageVerification` ligado ao `check` e regra de 80% nos pacotes `..service`, `..regra` (aplicar a regra a partir da fase 2; até lá só relatório).
  - Aceite: `.\dev.ps1 build` falha com código mal formatado; `.\dev.ps1 format` corrige; relatório JaCoCo em `build/reports/jacoco`.

- [x] **FIN-080 Configuração leve** · P · depende de: FIN-001
  - Threads virtuais ligadas (`spring.threads.virtual.enabled`); `spring.jpa.open-in-view=false`; cache do Thymeleaf desligado só no perfil `local`; actuator só com `health`; pool de conexões pequeno (Hikari com no máximo 5); DevTools apenas em `developmentOnly`.
  - Aceite: o contêiner `prod` sobe em menos de 5 segundos e funciona com limite de 512 MB de memória no compose (`mem_limit`); tempos e memória medidos e anotados no README.

- [x] **FIN-004 Base de testes com Testcontainers** · P · depende de: FIN-002
  - Classe base `IntegracaoTest` com PostgreSQL via Testcontainers, perfil `test`, bean `Clock` fixo em 2026-11-16. Os testes rodam no contêiner `ferramentas`, que usa o Docker do host pelo socket montado (`TESTCONTAINERS_HOST_OVERRIDE=host.docker.internal`).
  - Aceite: um teste de integração sobe o banco, roda o Flyway e passa.

- [x] **FIN-005 Configuração pt-BR e formatação** · P · depende de: FIN-001
  - `Locale` pt-BR, fuso `America/Sao_Paulo`, formatadores de `BigDecimal` (R$), `LocalDate` (dd/MM/yyyy) e competência (MM/yyyy); bean `#fmt` para templates.
  - Aceite: testes unitários de formatação para `73211.08` → `R$ 73.211,08`, `-1250` → `-R$ 1.250,00`, `2026-10-01` → `10/2026`.

- [x] **FIN-006 Tailwind no build** · M · depende de: FIN-001
  - Task Gradle `tailwind` que baixa o executável standalone do Tailwind CSS 4 (versão fixada no catálogo, para Windows e Linux) e gera o CSS; `processResources` depende dela. Sem Node e sem plugin de Node. Tokens de `docs/design/DESIGN.md` (cores, IBM Plex Sans, raios 6 e 8 px) no bloco `@theme` do CSS de entrada.
  - Aceite: `.\dev.ps1 build` gera `static/css/app.css`; com `.\dev.ps1 up`, o serviço `css` recompila sozinho ao alterar um template.

- [x] **FIN-007 Layout base e fragmentos iniciais** · M · depende de: FIN-005, FIN-006
  - `layout.html` com navegação lateral (computador) e inferior (celular), cabeçalho com nome do condomínio e menu do usuário. Fragmentos: botão (principal, secundário, perigoso), campo de formulário, badge de status, faixa de alerta, tabela responsiva (vira lista no celular), número de painel, mensagem flash.
  - HTMX incluído (o token CSRF entra no FIN-077).
  - Aceite: página `/dev/componentes` (só no perfil `local`) mostra todos os fragmentos; conferência visual contra o DESIGN.md (sem sombras, sem gradientes, uma cor de destaque).

### Épico USUÁRIOS

- [x] **FIN-008 Entidade Usuario e perfis** · P · depende de: FIN-004
  - Migração `usuario` (email único, nome, perfil, ativo, criado_em). Enum `Perfil` (LANCADOR, FINANCEIRO, SINDICO, REVISOR).
  - No perfil `local`, cria um usuário de exemplo por perfil (Lançador, Financeiro, Síndico, Revisor) se a tabela estiver vazia.
  - Aceite: teste de repositório; e-mail é gravado em minúsculas.

- [x] **FIN-009 Usuário em uso, sem login (provisório)** · M · depende de: FIN-008
  - Interface `UsuarioAtual` com `obter()` e `perfil()`. Todo código que precisa saber quem age (lançamento, aprovação, fechamento, Envers) usa só essa interface, nunca a sessão ou a request diretamente.
  - Implementação provisória `UsuarioAtualSessao`: seletor no cabeçalho com os usuários ativos, guardado na sessão HTTP, sem senha. Sem usuário escolhido, as telas internas redirecionam para `/escolher-usuario`.
  - Nos testes, `UsuarioAtualFixo` permite definir o usuário de cada cenário.
  - Aceite: trocar o usuário no cabeçalho muda o nome exibido e o autor gravado; teste de serviço com `UsuarioAtualFixo`. Na fase 7, só a implementação muda (FIN-075).

- [x] **FIN-010 Permissão por perfil nos serviços** · P · depende de: FIN-009
  - `VerificadorPerfil.exigir(Perfil...)`, chamado no início dos métodos de serviço que alteram dados, conforme a matriz da seção 4 da ESPECIFICACAO. Falha lança `AcessoNegadoException`, tratada com tela amigável. Menu esconde o que o perfil não pode usar.
  - É regra de negócio, não substitui a segurança da fase 7: continua valendo depois do login.
  - Aceite: teste parametrizado da matriz perfil × ação no nível de serviço.

**Pronto da fase 0:** sobe localmente; é possível escolher um usuário de cada perfil no seletor; a matriz de permissões nos serviços passa; layout base conferido.

---

## Fase 1. Cadastros e carga inicial

### Épico CADASTROS

- [x] **FIN-011 Auditoria Envers** · P · depende de: FIN-008
  - Envers configurado com `REVINFO` estendida (e-mail do usuário, data/hora). Tabelas `_aud` criadas por Flyway. `BaseEntity` com `criadoEm`, `criadoPor`, `atualizadoEm` (Spring Data Auditing).
  - Aceite: teste altera uma entidade auditada e lê duas revisões com autor correto.

- [x] **FIN-012 Categoria** · P · depende de: FIN-011
  - Entidade, migração, CRUD em Thymeleaf (lista com busca, formulário). Campos e regras da ESPECIFICACAO.
  - Aceite: FINANCEIRO cria e edita; demais perfis só leem; nome duplicado mostra erro no campo.

- [x] **FIN-013 Validador de CNPJ e CPF** · P · depende de: FIN-001
  - Anotação `@Documento` com verificação de dígitos; normaliza para só dígitos; formata para exibição.
  - Aceite: testes com CNPJ válido (`97458533000153`), inválido, CPF válido e inválido, vazio permitido.

- [x] **FIN-014 Fornecedor** · M · depende de: FIN-012, FIN-013
  - Entidade, migração, CRUD. Situação PENDENTE/ATIVO/INATIVO. LANCADOR cria (sempre PENDENTE); FINANCEIRO ativa e edita. Campo `grafias_antigas` só leitura. Lista com filtro "sem CNPJ/CPF".
  - Aceite: testes de permissão; filtro "sem documento" mostra os pendentes de documento.

- [x] **FIN-015 Conta** · P · depende de: FIN-011
  - Entidade, migração, CRUD (FINANCEIRO). Tipos CORRENTE, APLICACAO_FUNDO_RESERVA, CARTEIRA_DIGITAL; saldo inicial e data.
  - Aceite: CRUD funcional; só FINANCEIRO edita.

- [x] **FIN-016 Contrato** · M · depende de: FIN-014, FIN-012
  - Entidade, migração, CRUD com upload do PDF (usa FIN-018). Campos da ESPECIFICACAO. Ficha mostra despesas ligadas, parcelas pagas x totais e próxima parcela (calculados por consulta).
  - Aceite: ficha mostra "22 de 36" para o contrato de monitoramento após a carga das despesas (verificado na fase 2).

- [x] **FIN-017 Orçamento e alçada** · M · depende de: FIN-012
  - Orçamento: ano × categoria × mês, com edição em grade (12 meses por categoria) e anexo da ata. Alçada: linha vigente + histórico; nova alçada cria nova linha.
  - Aceite: único por ano + categoria + mês (erro amigável); alterar alçada preserva a anterior visível no histórico.

- [x] **FIN-018 Armazenamento de arquivos** · M · depende de: FIN-001
  - Interface `ArmazenamentoArquivos`, implementação local; validação de tipo e tamanho (10 MB; PDF, JPG, PNG, HEIC); SHA-256. Por enquanto o arquivo é servido por `/comprovantes/{id}` (a URL assinada entra no FIN-078).
  - Aceite: testes de upload válido, tipo proibido e arquivo grande.

- [x] **FIN-019 Cadastro de usuários** · P · depende de: FIN-009
  - CRUD de usuários (FINANCEIRO): e-mail, nome, perfil, ativo. Não permite desativar o último FINANCEIRO ativo.
  - Aceite: teste da regra do último FINANCEIRO.

### Épico CARGA

- [x] **FIN-020 Leitor de CSV e perfil `carga`** · P · depende de: FIN-001
  - Utilitário de leitura dos CSVs de `dados/` (UTF-8, cabeçalho, aspas). Perfil `carga` que roda os importadores e encerra a aplicação com resumo no log.
  - Aceite: teste lendo `categorias.csv` com 29 linhas.

- [x] **FIN-021 Importar categorias, fornecedores, contratos, alçadas e contas** · M · depende de: FIN-012 a FIN-017, FIN-020
  - Importação idempotente (chave natural: nome da categoria, nome do fornecedor, fornecedor + objeto do contrato). Contas iniciais: Sicoob conta corrente, aplicação do fundo de reserva (RDC Sicoob), conta Mercado Pago do condomínio.
  - Aceite: cria 29 categorias, 52 fornecedores, 10 contratos, 1 alçada vigente, 3 contas; rodar duas vezes não duplica.

- [x] **FIN-022 Tela de carga** · P · depende de: FIN-021
  - Tela restrita ao FINANCEIRO que roda a carga e mostra o resumo (criados, ignorados, erros por linha).
  - Aceite: teste web de acesso e execução.

**Pronto da fase 1:** carga cria os números do FIN-021; LANCADOR não edita categoria, alçada nem orçamento; histórico Envers visível em pelo menos um cadastro.

---

## Fase 2. Despesas e migração

### Épico DESPESAS

- [x] **FIN-023 Entidade Despesa e Comprovante** · M · depende de: FIN-016, FIN-018
  - Migração com todos os campos da ESPECIFICACAO, enums de status, forma de pagamento e origem; `codigo` sequencial (D0001…); `valor_total` calculado no service; restrições do banco descritas em ARQUITETURA, seção 3. Comprovante com tipo, arquivo ou `url_externa`, SHA-256.
  - Aceite: teste de integração grava e lê uma despesa completa; `CHECK` e `UNIQUE` funcionam.

- [x] **FIN-024 Estrutura de regras** · P · depende de: FIN-023
  - Interfaces `RegraBloqueio` (retorna violações com campo e mensagem) e `RegraAlerta` (retorna alertas); `ValidadorDespesa` executa todas as de bloqueio; mensagens em português no padrão do DESIGN.md.
  - Aceite: teste com duas regras falsas mostrando agregação de violações por campo.

- [x] **FIN-025 Regras B01, B02, B03, B05** · P · depende de: FIN-024
  - Valor positivo, total calculado, datas no intervalo, parcela entre 1 e total.
  - Aceite: testes unitários usando os casos de `ACHADOS.md` (D0059, D0300, D0163, D0182, D0328, D0504).

- [x] **FIN-026 Regra B04 duplicidade** · P · depende de: FIN-024
  - Fornecedor + NF + parcela + competência em despesa não cancelada.
  - Aceite: teste de serviço bloqueando a segunda despesa; despesa cancelada não bloqueia.

- [x] **FIN-027 Regra B06 série de parcelas do contrato** · M · depende de: FIN-024
  - Total de parcelas igual ao contrato; parcela não repete no mesmo contrato.
  - Aceite: testes reproduzindo D0037/D0038/D0364/D0365 ("01/01" num contrato de 36) e D0315 (18/46 num contrato de 48).

- [x] **FIN-028 Regra B07 fundo de reserva** · P · depende de: FIN-024
  - Origem FUNDO_RESERVA só com categoria que permite ou com comprovante tipo ATA.
  - Aceite: testes reproduzindo D0004 e D0005; com ata anexada, passa.

- [x] **FIN-029 Regras B08, B10, B11** · M · depende de: FIN-024
  - Comprovante NF ou BOLETO obrigatório; campos travados após APROVADA; justificativa quando o valor difere mais de 1% do contrato.
  - Aceite: testes para cada regra, incluindo tentativa de editar valor depois de aprovada.

- [x] **FIN-030 Tela Nova despesa** · G · depende de: FIN-025 a FIN-029, FIN-007
  - Formulário mobile-first conforme `docs/design/telas/nova-despesa.html` (se existir) e DESIGN.md. Busca de fornecedor e contrato (HTMX), preenchimento automático de categoria, parcela, total de parcelas e valor de referência; total exibido como texto; upload por câmera; erros por campo. Botões "Enviar para aprovação" e "Salvar rascunho".
  - Aceite: teste web do fluxo feliz e de cada erro de bloqueio; conferência visual no celular (largura 390 px) e no computador.

- [x] **FIN-031 Lista e filtros de despesas** · M · depende de: FIN-023, FIN-007
  - Tela Despesas com filtros (mês, fornecedor, categoria, status, com alerta, origem), paginação, ordenação por data e valor; HTMX nos filtros; tabela no computador, lista no celular.
  - Aceite: filtro "com alerta" + "origem fundo de reserva" funciona sobre os dados migrados.

- [x] **FIN-032 Ficha da despesa** · M · depende de: FIN-031
  - Detalhe com todos os campos, comprovantes, alertas, aprovações (vazio por enquanto) e histórico Envers recolhido.
  - Aceite: ficha de um migrado mostra `achados_migracao` só para usuários da gestão.

- [x] **FIN-033 Cancelamento com motivo** · P · depende de: FIN-032
  - Cancelar despesa LANCADA ou RECUSADA, com motivo obrigatório.
  - Aceite: despesa cancelada some das filas e continua na busca com status Cancelada.

### Épico ALERTAS

- [x] **FIN-034 Entidade Alerta e AlertaService** · P · depende de: FIN-024
  - Alerta com regra, mensagem, resposta, quem respondeu e quando. Serviço roda as regras ao salvar e ao mudar status, sem duplicar alerta igual. Tela para responder alerta.
  - Aceite: responder alerta grava autor e data; alerta respondido continua visível.

- [x] **FIN-035 Regras A01, A02, A05** · P · depende de: FIN-034
  - NF mais de 7 dias depois do pagamento; NF com mais de 180 dias à vista; competência no texto diferente do campo.
  - Aceite: testes com D0158, D0177, D0187, D0220 (A01), D0090, D0365 (A02), D0151, D0225, D0269 (A05).

- [x] **FIN-036 Regras A03 e A04** · M · depende de: FIN-034, FIN-016
  - Valor recorrente fora da média ± 2 desvios (mínimo 6 ocorrências); reajuste sem registro no contrato.
  - Aceite: A04 dispara para Guardia (jan/2026), síndico, Otis (dez/2025) e advogado nos dados migrados quando o contrato não tem reajuste registrado.

- [x] **FIN-037 Regras A06 e A10** · P · depende de: FIN-034
  - Mesma competência duas vezes para fornecedor e categoria (exceto contratos marcados como "pagamento em partes"); mesmo SHA-256 em duas despesas.
  - Aceite: A06 dispara para D0141 e D0188; contrato da obra da cobertura não dispara.

### Épico MIGRAÇÃO

- [x] **FIN-038 Importar despesas migradas** · G · depende de: FIN-023, FIN-021, FIN-034
  - Lê `despesas_migradas.csv`; status MIGRADA; comprovantes como `url_externa` (separar por vírgula e ponto e vírgula); data inválida fica vazia com `data_pagamento_original` preservada; regras de bloqueio não se aplicam; regras de alerta rodam. Linhas da categoria "Transferência interna" ficam marcadas para conversão em TransferenciaInterna na FIN-048.
  - Aceite: 553 linhas importadas (535 despesas e 18 marcadas como transferência); soma de `valor_liquido` das 553 linhas = R$ 2.278.731,57; idempotente.

### Épico ESPELHO DA PLANILHA (base)

- [x] **FIN-081 Cliente Google e autorização única** · M · depende de: FIN-001
  - `google-auth-library-oauth2-http` + `RestClient` para Sheets v4 e Drive v3 (sem os clientes Java gerados). Comando documentado no README que faz a autorização OAuth uma vez e grava o refresh token em `ESPELHO_TOKEN_PATH`, fora do repositório. O comando roda no contêiner `ferramentas`, com a porta de retorno do OAuth mapeada, e o token fica num volume nomeado montado também no contêiner `app`. Configuração: `espelho.planilha.id`, `espelho.modo` (`DESLIGADO`, `SIMULACAO`, `ATIVO`), padrão `DESLIGADO`.
  - Aceite: com uma **cópia** da planilha, o comando de diagnóstico lê o título e os cabeçalhos das três abas; nenhum segredo no repositório.

- [x] **FIN-082 Contrato de colunas e verificação** · M · depende de: FIN-081
  - `ContratoPlanilha` com as três abas, faixas de colunas e cabeçalhos exatos da seção 4 do ESPELHO_PLANILHA. `VerificadorPlanilha` confere cabeçalhos e localidade pt_BR. `FormatadorEspelho` converte valores (dinheiro como número, datas `dd/MM/yyyy`, apóstrofo em Parcelas e NF, maiúsculas, mês por extenso da competência).
  - Aceite: testes com os cabeçalhos de `dados/planilha_espelho_FinRPP_modelo.txt`; cabeçalho alterado bloqueia; `'02/06`, `'6.181` e chave de 44 dígitos preservados como texto; 2627.47 enviado como número.

- [x] **FIN-083 Fila de eventos do espelho (outbox)** · G · depende de: FIN-082
  - Tabela `espelho_evento` (aba, tipo de registro, id do registro, operação CRIAR/ATUALIZAR, conteúdo da linha em JSON, status PENDENTE/ENVIADO/ERRO/DIVERGENTE/BLOQUEADO, tentativas, último erro, linha na planilha, criado_em, enviado_em). Evento gravado na mesma transação da mudança de negócio.
  - Enviador `@Scheduled` a cada minuto, um evento por vez, em ordem: verifica contrato; procura `fin_id` por developer metadata; se não existe, calcula a próxima linha pela coluna A e grava com `values.update` no intervalo exato, depois cria o metadata; se existe, atualiza a mesma linha; lê de volta e compara. Nova tentativa com espera crescente; após 5 falhas, ERRO e alerta.
  - Aceite: testes com um servidor HTTP falso (WireMock ou MockRestServiceServer): queda no meio do envio não duplica a linha; colunas fora da faixa nunca aparecem em nenhuma requisição; nenhuma chamada a `append`, `deleteDimension` ou `insertDimension`; modo SIMULACAO não faz nenhuma escrita.

**Pronto da fase 2:** migração confere com os números do FIN-038; os casos de `ACHADOS.md` geram os alertas indicados; NF duplicada é bloqueada na tela; telas conferidas no celular.

---

## Fase 3. Aprovação e pagamento

### Épico APROVAÇÃO

- [x] **FIN-039 Entidade Aprovacao (só inserção)** · P · depende de: FIN-023
  - Migração com `REVOKE UPDATE, DELETE` para o usuário da aplicação; entidade imutável (`@Immutable`).
  - Aceite: teste confirma que UPDATE falha no banco.

- [x] **FIN-040 AprovacaoService** · G · depende de: FIN-039
  - `aprovar` e `recusar` com `@Transactional` e lock pessimista. Regras: aprovações exigidas pela alçada (1 ou 2), uma do FINANCEIRO e outra do SINDICO quando 2, autor diferente de quem lançou, sem aprovação repetida, ATA acima do limite de assembleia, fornecedor ATIVO, motivo obrigatório na recusa.
  - Aceite: testes para cada regra; teste de concorrência com duas threads aprovando ao mesmo tempo resulta em estado consistente.

- [x] **FIN-041 Fila A aprovar** · M · depende de: FIN-040, FIN-031
  - Tela conforme `telas/a-aprovar.html` e DESIGN.md; filtros Todas, Com alerta, Acima do limite; contador "1 de 2"; mostra só o que o usuário pode aprovar.
  - Aceite: SINDICO só vê na fila as que já têm a aprovação do FINANCEIRO ou que ele pode aprovar; LANCADOR não acessa.

- [x] **FIN-042 Aprovar e recusar na ficha** · M · depende de: FIN-040, FIN-032
  - Botões na ficha (HTMX), recusa abre campo de motivo; seção Aprovações em linha do tempo.
  - Aceite: teste web do fluxo; botão não aparece para quem lançou.

### Épico PAGAMENTO

- [x] **FIN-043 Tela A pagar e marcar como paga** · M · depende de: FIN-040
  - Lista de APROVADAS por vencimento; marcar como paga com data, conta e comprovante de pagamento (opcional).
  - Aceite: status muda para PAGA; só campos permitidos por B10 são aceitos.

### Épico NOTIFICAÇÕES

- [x] **FIN-044 Infraestrutura de e-mail** · P · depende de: FIN-002
  - EmailService com templates Thymeleaf de texto; envio após commit (`@TransactionalEventListener`); Mailpit no local.
  - Aceite: teste de integração verifica e-mail enviado só quando a transação confirma.

- [x] **FIN-045 E-mails do fluxo de aprovação** · P · depende de: FIN-044, FIN-040
  - Despesa lançada → FINANCEIRO; 1ª de 2 aprovações → SINDICO; aprovada ou recusada → quem lançou; origem fundo de reserva → SINDICO e REVISOR.
  - Aceite: testes conferem destinatários e assunto de cada evento.

### Épico ESPELHO DA PLANILHA (despesas)

- [x] **FIN-084 Espelhar despesas pagas** · M · depende de: FIN-083, FIN-043
  - Marcar como PAGA gera evento CRIAR na aba Despesas (colunas A–P, mapeamento da seção 4). Correção de despesa paga em mês aberto gera ATUALIZAR. Despesas MIGRADA nunca geram evento. Comprovantes enviados à pasta do sistema no Drive, com os links na coluna P.
  - Aceite: em uma cópia da planilha, pagar uma despesa cria exatamente uma linha ao fim dos dados, com valores conferidos pela leitura de volta, sem alterar as tabelas de resumo ao lado (fora a soma recalculada pelo próprio Google); anexar comprovante depois atualiza só a coluna P da mesma linha.

**Pronto da fase 3:** todos os testes do FIN-040 passam; fluxo completo lançar → aprovar (1 e 2 aprovações) → pagar funciona na tela; e-mails chegam no Mailpit; despesa paga aparece na cópia da planilha.

---

## Fase 4. Entradas, transferências e extrato

### Épico ENTRADAS

- [x] **FIN-046 Entrada** · M · depende de: FIN-015, FIN-018
  - Entidade, migração, telas de lançamento e lista. Origens da ESPECIFICACAO. Adiantamento da garantidora destacado como dívida.
  - Aceite: lançamento de adiantamento de R$ 10.000,00 aparece no relatório como dívida, não como receita.

- [x] **FIN-047 Transferência interna** · M · depende de: FIN-015
  - Entidade, migração, telas. Conta origem e destino, valor, tarifa, motivo. Aplicação e resgate do fundo de reserva usam este registro.
  - Aceite: resgate de R$ 13.567,00 com tarifa de R$ 268,66 registra as duas contas e a tarifa separadamente.

- [x] **FIN-048 Converter transferências migradas** · P · depende de: FIN-047, FIN-038
  - As 18 linhas da categoria "Transferência interna" viram TransferenciaInterna (Sicoob → Mercado Pago).
  - Aceite: 18 transferências, R$ 4.399,50; nenhuma delas aparece como despesa.

### Épico EXTRATO

- [x] **FIN-049 Parser OFX** · M · depende de: FIN-001
  - Lê SGML (OFX 1.x) e XML (OFX 2.x), ISO-8859-1 e UTF-8: `ACCTID`, `STMTTRN` (`FITID`, `DTPOSTED`, `TRNAMT`, `NAME`, `MEMO`), saldo final (`LEDGERBAL`). Valores com ponto ou vírgula decimal.
  - Aceite: testes com fixtures SGML e XML criadas no projeto, incluindo crédito, débito, memo com acento e data com fuso.

- [x] **FIN-050 Importação de extrato** · M · depende de: FIN-049, FIN-015
  - Upload de OFX na tela; associa à Conta pelo `ACCTID` (ou escolha manual); grava `LancamentoExtrato` idempotente (conta + FITID); guarda o arquivo original; registra saldo final informado pelo banco.
  - Aceite: importar o mesmo arquivo duas vezes não duplica; resumo "61 lançamentos, 0 novos" na segunda vez.

### Épico CONCILIAÇÃO

- [x] **FIN-051 Conciliação automática** · M · depende de: FIN-050, FIN-043, FIN-046, FIN-047
  - Saídas: despesa PAGA ou MIGRADA, mesmo valor líquido, mesma conta, data até 3 dias; senão transferência; senão SEM_CORRESPONDENTE; mais de uma candidata: AMBIGUO. Entradas: mesma lógica com Entrada. Despesa conciliada vira CONCILIADA.
  - Aceite: teste com fixture que contém os três casos; caso ambíguo real: duas contas da Equatorial de R$ 126,35 em 16/10/2026 (D0525 e D0526).

- [x] **FIN-052 Tela de conciliação** · M · depende de: FIN-051
  - Conforme `telas/conciliacao.html`: resumo, seções Sem lançamento, Ambíguos, Conciliados; vincular manualmente com motivo; criar despesa a partir de uma saída.
  - Aceite: vínculo manual grava método MANUAL, autor e motivo.

- [x] **FIN-053 Aviso de saída sem lançamento** · P · depende de: FIN-051, FIN-044
  - E-mail ao FINANCEIRO e ao SINDICO para cada lançamento SEM_CORRESPONDENTE.
  - Aceite: teste de destinatários.

- [x] **FIN-054 Tarifas bancárias pelo extrato** · P · depende de: FIN-051
  - Saída identificada como tarifa (memo configurável, ex.: "TARIFA", "TAR ") pode gerar despesa de categoria "Tarifas bancárias" já conciliada, dispensando comprovante (exceção à B08 documentada).
  - Aceite: tarifa do extrato vira despesa conciliada sem comprovante e sem violar B08.

### Épico ESPELHO DA PLANILHA (entradas e fundo)

- [x] **FIN-085 Espelhar entradas** · P · depende de: FIN-083, FIN-046
  - Entrada lançada gera evento na aba Entradas (A–I); correção em mês aberto gera ATUALIZAR. Origem TRANSFERENCIA_INTERNA não gera evento.
  - Aceite: repasse da garantidora aparece como `Garantidora de Crédito`; reserva de churrasqueira como `Entradas Eventuais`.

- [x] **FIN-086 Espelhar aplicações e resgates do fundo** · P · depende de: FIN-083, FIN-047
  - Transferência entre conta corrente e conta do fundo de reserva gera evento na aba Fundo de Reserva/Poupança (A–J), com Valor Bruto = valor + tarifa. Outras transferências seguem o ponto 2 da seção 8 do ESPELHO_PLANILHA (perguntar).
  - Aceite: resgate de R$ 923,00 com tarifa de R$ 15,05 grava Valor Bruto R$ 938,05 e Movimentação `Resgate`.

**Pronto da fase 4:** fixture de OFX conciliada corretamente; importação idempotente; transferências migradas convertidas; entradas e movimentos do fundo aparecem na cópia da planilha.

---

## Fase 5. Fechamento e trilha de auditoria

### Épico FECHAMENTO

- [x] **FIN-055 Entidade Fechamento e checklist** · M · depende de: FIN-051, FIN-034
  - Serviço que avalia as pré-condições da ESPECIFICACAO (extrato completo, nada pendente ou ambíguo, alertas respondidos, saldo calculado = extrato por conta; a quinta, espelho sem pendências, entra no FIN-088) e devolve o estado de cada uma.
  - Aceite: testes para cada pré-condição falhando isoladamente.

- [x] **FIN-056 Fechar e assinar** · M · depende de: FIN-055
  - FINANCEIRO fecha quando o checklist está verde; REVISOR assina; grava saldos por conta.
  - Aceite: não fecha com pré-condição vermelha; só REVISOR assina; mês assinado fica disponível ao painel público.

- [x] **FIN-057 Bloqueio de mês fechado (B09)** · P · depende de: FIN-056
  - Nenhuma criação ou edição em despesa, entrada, transferência ou conciliação de mês fechado.
  - Aceite: teste tentando editar despesa de mês fechado.

- [x] **FIN-058 Estorno** · M · depende de: FIN-057
  - Estornar despesa de mês fechado criando despesa negativa ligada (`estorno_de`) no mês aberto, com motivo e aprovação normal.
  - Aceite: saldo do mês aberto reflete o estorno; mês fechado não muda.

- [x] **FIN-059 Tela de fechamento** · M · depende de: FIN-056
  - Checklist visual com o estado de cada item e link para resolver; botões Fechar e Assinar.
  - Aceite: teste web de acesso por perfil.

### Épico AUDITORIA

- [x] **FIN-060 Histórico na ficha** · M · depende de: FIN-011, FIN-032
  - Ficha da despesa mostra linha do tempo única com alterações (Envers), aprovações, alertas e respostas, conciliação.
  - Aceite: cada evento mostra quem, quando e o que mudou (campo, antes, depois).

- [x] **FIN-061 Alertas A07, A08, A09 e lembretes** · M · depende de: FIN-034, FIN-017, FIN-044
  - A07 fundo de reserva; A08 categoria acima do orçamento no mês; A09 aprovada há mais de 5 dias sem pagamento (diário 8h); lembrete de fechamento no dia 5.
  - Aceite: testes com `Clock` fixo para os agendamentos.

### Épico ESPELHO DA PLANILHA (conferência)

- [x] **FIN-087 Espelhar estornos** · P · depende de: FIN-084, FIN-085, FIN-058
  - Estorno de despesa ou entrada já espelhada cria nova linha com valores negativos e item "ESTORNO DE <código>: <motivo>". A linha original não é alterada nem apagada.
  - Aceite: depois do estorno, a soma das duas linhas na planilha é zero.

- [x] **FIN-088 Conferência planilha x sistema** · M · depende de: FIN-087, FIN-055
  - Rotina semanal e sob demanda: para cada linha com `fin_id`, compara com o registro do sistema; lista eventos em ERRO, DIVERGENTE ou BLOQUEADO; depois da data de virada, lista linhas sem `fin_id` (digitadas à mão). Nova pré-condição do fechamento: **espelho do mês sem pendências**.
  - Aceite: alterar um valor à mão na cópia da planilha gera divergência na conferência e impede o fechamento do mês até ser resolvida.

- [x] **FIN-089 Tela do espelho** · M · depende de: FIN-088
  - Tela do FINANCEIRO: modo atual, planilha conectada, fila (pendentes, erros, divergências) com a linha da planilha e o motivo, botão "Reenviar" e o resultado da última conferência. Aviso no Início quando houver erro.
  - Aceite: um evento em ERRO pode ser reenviado pela tela e passa para ENVIADO.

**Pronto da fase 5:** um mês de teste só fecha com as cinco pré-condições verdes; edição de mês fechado falha; estorno funciona; histórico completo visível.

---

## Fase 6. Painéis e relatórios

### Épico PAINEL DA GESTÃO

- [x] **FIN-062 Tela Início** · M · depende de: FIN-041, FIN-043, FIN-052
  - Conforme `telas/inicio.html`: pago no mês (com comparação ao mês anterior), pago com fundo de reserva, pendências por perfil, gasto por categoria, parcelas vencendo em 30 dias.
  - Aceite: com os dados migrados e mês 10/2026: pago no mês R$ 193.074,81; fundo de reserva R$ 8.569,55.

### Épico RELATÓRIOS

- [x] **FIN-063 Previsto x realizado** · M · depende de: FIN-017, FIN-031
  - Por categoria e mês, com diferença e percentual; filtro de período.
  - Aceite: total realizado de nov/2025 a out/2026 por categoria confere com a soma das despesas, excluindo transferências.

- [x] **FIN-064 Fundo de reserva** · M · depende de: FIN-047, FIN-031
  - Pago com origem fundo de reserva por mês, resgates, aplicações e tarifas de resgate.
  - Aceite: de nov/2025 a out/2026, R$ 153.839,01 pagos com origem fundo de reserva nos dados migrados.

- [x] **FIN-065 Fornecedores e contratos** · M · depende de: FIN-016, FIN-036
  - Gasto por fornecedor em 12 meses; contratos com valor de referência, reajustes observados e registrados, parcelas restantes.
  - Aceite: Guardia mostra reajuste de R$ 66.675,00 para R$ 73.211,08 (+9,8%).

- [x] **FIN-066 Exportação CSV e PDF do mês** · M · depende de: FIN-063
  - CSV de despesas filtradas; PDF da prestação de contas mensal (resumo, categorias, despesas) gerado a partir de template Thymeleaf (OpenHTMLtoPDF).
  - Aceite: PDF abre com acentos corretos e valores formatados.

### Épico TRANSPARÊNCIA

- [x] **FIN-067 Painel público** · G · depende de: FIN-056, FIN-063, FIN-064
  - `/transparencia` sem login, conforme `telas/painel-publico.html`: seletor de meses assinados, resumo, para onde vai o dinheiro, previsto x realizado, contratos, despesas do mês com link para o comprovante (URL assinada no FIN-078). Fornecedor do tipo MORADOR aparece como "Reembolso a morador".
  - Aceite: teste web confirma que nenhuma resposta pública contém nome de morador, CPF, dados bancários ou o texto de achados; mês não assinado retorna 404.

- [x] **FIN-068 Revisão de acessibilidade e celular** · M · depende de: FIN-062, FIN-067
  - Contraste AA, navegação por teclado, rótulos de formulário, alvos de 44 px, telas em 390 px.
  - Aceite: lista de verificação preenchida no PR; sem erros críticos no Lighthouse de acessibilidade nas telas principais.

**Pronto da fase 6:** painel público abre sem escolher usuário, só com meses assinados e sem dados pessoais; relatórios conferem com os números das tasks.

---

## Fase 7. Segurança e acesso

Tudo o que foi adiado das fases anteriores. Nenhuma regra de negócio muda aqui: só a forma de identificar quem está usando o sistema e a proteção das rotas.

### Épico SEGURANÇA

- [x] **FIN-074 Login com Google restrito** · M · depende de: FIN-068
  - Dependências spring-security, oauth2-client e spring-security-test. `OAuth2UserService` que carrega o usuário pelo e-mail e atribui `ROLE_<PERFIL>`; e-mail não cadastrado ou inativo vê a tela "Acesso não liberado". Usuário inicial FINANCEIRO criado a partir de `APP_ADMIN_EMAIL`.
  - Aceite: teste com `oauth2Login()` para usuário ativo, inativo e inexistente; README explica como criar as credenciais OAuth no Google Cloud.

- [x] **FIN-075 UsuarioAtual pelo login** · P · depende de: FIN-074
  - Nova implementação `UsuarioAtualSeguranca`, lendo o `SecurityContext`. O seletor de usuário passa a existir só no perfil `local` e nunca é carregado em `prod`.
  - Aceite: todos os testes existentes passam sem alteração de regra; teste confirma que `/escolher-usuario` não existe no perfil `prod`.

- [x] **FIN-076 Mapa de acesso por rota** · P · depende de: FIN-075
  - `SecurityFilterChain` com rotas públicas (`/transparencia/**`, estáticos, login) e demais autenticadas. `@PreAuthorize` habilitado; `sec:authorize` nos menus.
  - Aceite: teste parametrizado que percorre a matriz perfil × rota da seção 4 da ESPECIFICACAO e confere 200 ou 403.

- [x] **FIN-077 CSRF em formulários e HTMX** · P · depende de: FIN-076
  - CSRF ligado; HTMX envia o token por meta tag e `hx-headers`.
  - Aceite: POST sem token retorna 403; todas as telas com formulário continuam funcionando.

- [x] **FIN-078 Comprovantes por URL assinada** · M · depende de: FIN-076
  - `ArmazenamentoArquivos.urlAssinada(validade)`; `/comprovantes/{id}` exige login; painel público usa link assinado de validade curta, só para meses assinados.
  - Aceite: testes de URL válida, expirada e adulterada; comprovante de mês não assinado não abre pelo painel.

- [x] **FIN-079 Endurecimento e revisão** · M · depende de: FIN-077, FIN-078
  - Cabeçalhos de segurança, cookie de sessão `Secure`, `HttpOnly`, `SameSite=Lax`; tempo de sessão; segredos só em variáveis de ambiente (`.env.example`); logs sem dados pessoais; revisão contra o OWASP Top 10 registrada em `docs/SEGURANCA.md`.
  - Aceite: checklist preenchido; nenhum segredo no repositório (busca no histórico do git).

**Pronto da fase 7:** cada perfil entra com Google; e-mail não cadastrado é recusado; a matriz de rotas passa; painel público continua aberto e sem dados pessoais.

---

## Fase 8. Implantação

### Épico ENTREGA

- [x] **FIN-069 Armazenamento S3-compatível** · M · depende de: FIN-078
  - Implementação de `ArmazenamentoArquivos` para S3-compatível, perfil `prod`.
  - Aceite: teste de integração com contêiner compatível com S3 (ex.: MinIO via Testcontainers).

- [x] **FIN-070 Imagem e configuração de produção** · M · depende de: FIN-069
  - Imagem do alvo `prod` do `Dockerfile` (FIN-002), `compose.prod.yaml` de referência, `application-prod.yml` só com variáveis de ambiente, logs em JSON sem dados pessoais, actuator `health` exposto e o resto fechado.
  - Aceite: imagem sobe com variáveis de exemplo e PostgreSQL externo.

- [ ] **FIN-071 Deploy e backup** · M · depende de: FIN-070
  - Publicação em um provedor com PostgreSQL gerenciado, HTTPS e domínio; backup diário do banco testado com restauração.
  - Aceite: restauração de backup em ambiente separado documentada e executada uma vez.

- [x] **FIN-072 Manual de operação** · P · depende de: FIN-071
  - `docs/OPERACAO.md`: cadastrar usuário, importar extrato, conciliar, fechar o mês, responder alertas, restaurar backup, trocar alçada.
  - Aceite: o responsável financeiro consegue fechar um mês de teste seguindo só o manual.

- [ ] **FIN-073 Operação em paralelo** · G · depende de: FIN-072, FIN-089
  - Um mês real operado no sistema e nos formulários ao mesmo tempo. O espelho grava numa **cópia** da planilha; ao fim do mês, a cópia é comparada com a planilha real, aba por aba, além dos totais por categoria e saldo.
  - Aceite: diferença zero ou explicada.

- [ ] **FIN-090 Virada para a planilha real** · P · depende de: FIN-073
  - Formulários Google deixam de aceitar respostas; `espelho.planilha.id` passa a apontar para a planilha real; `espelho.modo=ATIVO`; data da virada registrada. A planilha continua em uso como espelho, não é arquivada.
  - Aceite: o primeiro pagamento depois da virada aparece na planilha real com `fin_id`; a conferência não acusa linhas sem `fin_id`.

**Pronto da fase 8:** um mês real fechado e assinado no sistema, com totais iguais à planilha, painel público publicado e a planilha FinRPP recebendo o espelho.

---

## Fase 9. Visual

Converte as telas de `docs/design/telas/` (Stitch) em templates e fragmentos Thymeleaf. Só visual: nenhuma regra de negócio muda e os testes web existentes continuam passando. Em conflito, o `DESIGN.md` vence o HTML do Stitch (fundo `#F7F7F5`, textos com acento, sem fonte de ícones externa, sem dados inventados como nome do condomínio, unidades ou versão). Partes repetidas viram fragmentos em `templates/fragmentos/`. O mês continua escolhido em cada tela; seletor global de competência no cabeçalho fica fora desta fase.

### Épico VISUAL

- [x] **FIN-091 Layout e menu agrupado** · M · depende de: FIN-079
  - Menu lateral em grupos: Início; Despesas (lista, nova, a aprovar, a pagar); Banco (extrato, conciliação, entradas, transferências); Fechamento; Relatórios; Cadastros; Administração (usuários, espelho, carga). Cada item continua visível só para quem tem a permissão. Página `/cadastros` com atalhos para cada cadastro. No celular, barra inferior com até 4 atalhos do perfil e "Mais", que abre o menu completo. Ícones em SVG só onde ajudam (alerta, anexar, aprovar).
  - Aceite: teste web do menu por perfil (grupos e itens visíveis); conferência visual em 390 px e 1280 px.

- [x] **FIN-092 Início conforme o Stitch** · M · depende de: FIN-091
  - Conforme `telas/inicio-desktop.html` e `telas/inicio-mobile.html`: faixa de pendência com link para resolver, até quatro números de painel, gasto por categoria com barra horizontal e linha "Outras somam", tabela de parcelas vencendo em 30 dias.
  - Aceite: teste web com e sem pendências; tela vazia diz o que vai aparecer ali.

- [x] **FIN-093 A aprovar conforme o Stitch** · M · depende de: FIN-091
  - Conforme `telas/a-aprovar.html`: filtros Todas, Com alerta e Acima do limite; coluna de aprovações ("1 de 2"); linha com alerta em `alerta-fundo` com o texto curto embaixo do fornecedor; lista no celular.
  - Aceite: teste web de cada filtro; conferência visual.

- [x] **FIN-094 Ficha da despesa conforme o Stitch** · M · depende de: FIN-091
  - Conforme `telas/ficha-despesa.html`: cabeçalho com fornecedor, status e valor líquido; faixa de alerta; detalhes em duas colunas; comprovantes; aprovações por pessoa; histórico recolhível.
  - Aceite: teste web da ficha com alerta, com aprovação parcial e paga.

- [x] **FIN-095 Nova despesa conforme o Stitch** · M · depende de: FIN-091
  - Conforme `telas/nova-despesa.html` (a variante é só referência), mobile-first, mantendo a busca HTMX, o upload por câmera e os erros por campo do FIN-031.
  - Corrigir (achados na conferência do FIN-093): valor em formato brasileiro ("150,00") é recusado com mensagem técnica em inglês; após erro, a tela perde a data da NF e o valor; o total calculado na tela lê "150.00" como R$ 15.000,00.
  - Aceite: testes web do FIN-031 passando; conferência visual em 390 px.

- [x] **FIN-096 Conciliação conforme o Stitch** · M · depende de: FIN-091
  - Conforme `telas/conciliacao.html`: movimentos do extrato e lançamentos lado a lado, sugestões de par, pendências destacadas.
  - Aceite: testes web da conciliação passando; conferência visual.

- [x] **FIN-097 Fechamento e Espelho conforme o Stitch** · M · depende de: FIN-091
  - Conforme `telas/fechamento.html` e `telas/espelho.html`: checklist do fechamento com o estado de cada item e link para resolver; situação do espelho com contadores e erros.
  - Aceite: testes web passando; conferência visual.

- [x] **FIN-098 Painel dos moradores conforme o Stitch** · M · depende de: FIN-091
  - Conforme `telas/painel-publico.html` e o padrão gov.br do DESIGN.md. Nunca mostra nome de morador, unidade, CPF, dados bancários nem achados.
  - Aceite: testes do painel público passando, incluindo os de dados pessoais; conferência visual.

- [ ] **FIN-099 Ficha do fornecedor e revisão final** · P · depende de: FIN-092 a FIN-098
  - Ficha do fornecedor conforme `telas/fornecedor.html`. Revisão de todas as telas em 390 px e 1280 px com prints de antes e depois.
  - Aceite: nenhuma tela com estilo solto fora dos fragmentos; prints anexados ao relatório da fase.

- [x] **FIN-100 Busca, filtros, ordenação e paginação nas listas** · M · depende de: FIN-091
  - Padrão único de lista conforme `telas/lista-padrao.html`: busca por texto sem diferença de acento nem maiúscula, filtros com "Filtros ativos" removíveis um a um, ordenação por coluna só pela lista branca (parâmetro inválido cai no padrão), paginação no banco (`Pageable`, 25 por página, opções 25/50/100), estado na URL (`q`, filtros, `ordem`, `pagina`, `tamanho`), HTMX troca só a tabela e tudo funciona sem JavaScript. Fragmentos em `fragmentos/lista.html` e objeto auxiliar `comum.lista`. No celular, cartões, paginação compacta e alvos de 44 px.
  - Nesta task: infraestrutura comum, Despesas e Alertas.
  - Aceite: listas paginadas no banco, estado na URL, fragmentos compartilhados; teste web de cada lista com página 2, ordenação por coluna, um filtro, busca e `ordem` inválida sem erro 500; conferência visual em 390 px e 1280 px.

- [x] **FIN-101 Padrão de lista nos cadastros** · P · depende de: FIN-100
  - Fornecedores, Contratos, Categorias, Contas e Usuários com o padrão do FIN-100.
  - Aceite: o mesmo do FIN-100 para cada cadastro.

- [x] **FIN-102 Padrão de lista em Entradas, Transferências, Extrato e A pagar** · M · depende de: FIN-100
  - Entradas (totais do topo valem para todo o resultado filtrado, calculados no banco), Transferências, histórico de importações do Extrato e fila A pagar (depois de pagar, volta para a mesma página e filtros). A conciliação fica no FIN-096.
  - Aceite: o mesmo do FIN-100 para cada tela.

**Pronto da fase 9:** todas as telas do Stitch convertidas, menu agrupado em uso por todos os perfis e nenhuma regressão nos testes.

---

## Fora do escopo da primeira versão

Cobrança e inadimplência por unidade, integração direta com API de banco, leitura automática de NF por OCR, aplicativo nativo, multi-condomínio.
