# Financeiro do Condomínio

Controle de despesas, aprovação, conciliação bancária e prestação de contas do condomínio. Java 25, Spring Boot 4, Gradle, Thymeleaf, PostgreSQL.

## Pré-requisitos

Só Docker Desktop (com WSL 2) e Git. Java, Gradle, PostgreSQL e o resto rodam em contêineres.

## Versões usadas

| Item | Versão | Observação |
| --- | --- | --- |
| Java | 25 LTS (imagem `eclipse-temurin:25-jdk`) | Toolchain do Gradle |
| Spring Boot | 4.1.2 | Última versão GA encontrada em 19/11/2026 |
| Gradle | 9.9.1 | Wrapper, build em Kotlin DSL |
| Hibernate Envers | 7.4.13.Final | Versão gerenciada pelo BOM do Spring Boot |
| Thymeleaf Layout Dialect | 4.0.1 | Fora do BOM; versão em `gradle/libs.versions.toml` |
| PostgreSQL | 16.16 | Imagem `postgres:16.16` do compose |
| Mailpit | v1.34.0 | E-mail de teste; tela em `localhost:8025` |

As versões do Gradle e das bibliotecas ficam centralizadas em `gradle/libs.versions.toml`.

## Ambiente local

Só Docker Desktop (com WSL 2) e Git. Na primeira vez, na pasta do projeto:

```powershell
.\dev.ps1 up        # sobe app, banco e Mailpit; cria .env a partir de .env.example
.\dev.ps1 build     # build completo: testes, formatação e JaCoCo
.\dev.ps1 down      # para tudo; os dados do banco são preservados
```

Outros comandos: `logs [servico]`, `test`, `format`, `gradle <tarefa>`, `psql`, `espelho-auth`, `espelho-diagnostico`.

## Espelho na planilha Google (FIN-081)

O espelho nasce desligado (`ESPELHO_MODO=DESLIGADO`). Para testar contra uma **cópia** da planilha FinRPP (nunca a planilha real antes da virada):

1. Preencha no `.env` (fora do Git): `ESPELHO_CLIENT_ID`, `ESPELHO_CLIENT_SECRET` e `ESPELHO_PLANILHA_ID` (ID da cópia).
2. Faça a autorização OAuth única (abre uma URL no navegador e grava o *refresh token* no volume nomeado `espelho-token`, montado em `/espelho-token/google-token.json` tanto em `ferramentas` quanto em `app`):
   ```powershell
   .\dev.ps1 espelho-auth
   ```
3. Rode o diagnóstico para conferir o título, a localidade (`pt_BR`) e os cabeçalhos das três abas (`Despesas`, `Entradas`, `Fundo de Reserva/Poupança`):
   ```powershell
   .\dev.ps1 espelho-diagnostico
   ```

Nenhum segredo ou token é gravado no repositório.

O serviço `css` recompila `app.css` (Tailwind standalone, sem Node) quando um template muda. Ele usa polling de 1 segundo, porque o bind mount do Windows não repassa eventos de arquivo.

- Aplicação: `http://localhost:8080`
- Mailpit: `http://localhost:8025`
- Banco: `127.0.0.1:5432` (usuário e senha em `.env`)

O cache do Gradle fica em volumes separados para o app e para as ferramentas, porque o `bootRun` mantém um lock do cache enquanto roda.

## Como começar com o Claude Code

```powershell
cd C:\Workspace\financeiro-condominio
git init
claude
```

Peça: "Leia o CLAUDE.md e os documentos em docs/ e inicie a fase 0: liste as tasks, a ordem e o que você vai precisar de mim."

## Desempenho da imagem de produção (FIN-080)

Medido com `docker compose --profile prod-teste up -d app-prod` (limite de 512 MB, Spring Boot 4.1.2 sem tela ainda):

| Medida | Resultado |
| --- | --- |
| Tempo de subida (`Started ... in`) | 4,46 s (3 medições sem flags: 4,3 a 5,9 s) |
| Memória em uso após a subida | 178 MB de 512 MB (sem flags: cerca de 240 MB) |
| `/actuator/health` | 200 |

As flags `-XX:+UseSerialGC -XX:TieredStopAtLevel=1` estão no `ENTRYPOINT` do alvo `prod`. A medida mudará conforme as telas e o Flyway entrarem.

## Documentos

- `CLAUDE.md`: instruções permanentes para o Claude Code.
- `docs/PLANO.md`: fases, prazos estimados e o que depende de você.
- `docs/ESPELHO_PLANILHA.md`: como o sistema reflete os registros na planilha FinRPP.
- `docs/BACKLOG.md`: as 90 tasks, com critério de aceite e dependências.
- `docs/ESPECIFICACAO.md`: perfis, modelo de dados, regras e telas.
- `docs/ARQUITETURA.md`: pacotes, camadas, banco, segurança, testes e entrega.
- `docs/ACHADOS.md`: erros reais da planilha, que viram testes.
- `docs/design/`: regras visuais (DESIGN.md), pedidos para o Stitch e telas exportadas.
- `dados/`: planilha original, planilha normalizada e CSVs de carga inicial.

## Segurança e acesso (Fase 7)

O sistema usa **Spring Security** com login padrão por **e-mail e senha (BCrypt)** e um perfil **Administrador (`ADMIN`)** dedicado à gestão de usuários, senhas, cadastros, carga inicial e espelho — sem aprovar despesas nem assinar fechamentos, preservando a segregação de funções.

- **Administrador inicial**: defina `APP_ADMIN_EMAIL` e `APP_ADMIN_SENHA` no `.env` (ou variáveis de ambiente do servidor). Na primeira subida, o usuário `ADMIN` é criado automaticamente (nunca registre senhas no Git).
- **Ambiente local (`local`)**: os 5 usuários de exemplo (`admin`, `lancador`, `financeiro`, `sindico`, `revisor` `@exemplo.local`) nascem com senha `admin123`, e o seletor rápido (`/escolher-usuario`) fica disponível apenas no perfil `local` (desabilitado em `prod`).
- **Login opcional com Google OAuth2**: para ativar o botão **"Entrar com Google"** na tela `/login`:
  1. No Google Cloud Console, crie um cliente OAuth 2.0 do tipo **Aplicativo da Web**.
  2. Cadastre a URI de redirecionamento autorizada: `http://localhost:8080/login/oauth2/code/google` (em produção: `https://<seu-dominio>/login/oauth2/code/google`).
  3. Defina `GOOGLE_CLIENT_ID` e `GOOGLE_CLIENT_SECRET` no `.env` (fora do Git). Apenas e-mails previamente cadastrados e ativos em `/cadastros/usuarios` têm acesso liberado.
- **URLs assinadas de comprovantes**: defina `SEGURANCA_URL_SEGREDO` com um valor aleatório longo em produção (ex.: 32+ bytes).

Os dados em `dados/` são do condomínio. Se o repositório for para o GitHub, mantenha-o privado.
