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

As versões ficam centralizadas em `gradle/libs.versions.toml`.

## Build (provisório)

Até o script `dev.ps1` existir (FIN-002), o build roda em um contêiner com JDK 25, sem Java no Windows:

```powershell
cd C:\Workspace\financeiro-condominio
docker run --rm -v "${PWD}:/app" -w /app eclipse-temurin:25-jdk sh -c "chmod +x gradlew && ./gradlew build -x test --no-daemon"
```

## Como começar com o Claude Code

```powershell
cd C:\Workspace\financeiro-condominio
git init
claude
```

Peça: "Leia o CLAUDE.md e os documentos em docs/ e inicie a fase 0: liste as tasks, a ordem e o que você vai precisar de mim."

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

Login com Google e as demais proteções de segurança ficam para a fase 7. Até lá, o sistema roda só localmente, com um seletor de usuário no cabeçalho.

Os dados em `dados/` são do condomínio. Se o repositório for para o GitHub, mantenha-o privado.
