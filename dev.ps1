# Comandos do dia a dia. So chama docker compose; Java e Gradle rodam em contêineres.
# Uso: .\dev.ps1 <comando> [argumentos]
#   up       sobe o ambiente (app, db, mailpit) em segundo plano
#   down     para o ambiente; os volumes (banco, cache, comprovantes) são preservados
#   logs     acompanha os logs (padrao: app); ex.: .\dev.ps1 logs db
#   build    build completo: testes, formatação e JaCoCo (./gradlew build)
#   test     só os testes (./gradlew test)
#   format   corrige a formatação (./gradlew spotlessApply; disponível a partir do FIN-003)
#   gradle   qualquer tarefa do Gradle; ex.: .\dev.ps1 gradle dependencies
#   psql     abre o psql no banco local
#   espelho-auth         faz a autorização OAuth única do Google (porta 8888)
#   espelho-diagnostico  lê título e cabeçalhos das 3 abas na planilha configurada

param(
    [Parameter(Position = 0)]
    [string]$Comando = "ajuda",

    [Parameter(Position = 1, ValueFromRemainingArguments = $true)]
    [string[]]$Resto
)

# Native commands (docker) escrevem progresso no stderr; o erro real e checado por $LASTEXITCODE.
$ErrorActionPreference = "Continue"
Set-Location $PSScriptRoot

function Garantir-Env {
    if (-not (Test-Path ".env")) {
        Copy-Item ".env.example" ".env"
        Write-Host "Arquivo .env criado a partir de .env.example (valores locais)."
    }
}

function Invoke-Gradle {
    param([string]$Argumentos)
    # O bit de execução do gradlew não sobrevive ao Windows; o chmod roda dentro do contêiner.
    # Cache de projeto em volume próprio: o .gradle/ do bind mount é compartilhado com o app.
    docker compose run --rm ferramentas sh -c "chmod +x gradlew && ./gradlew $Argumentos --project-cache-dir /gradle-cache/project-tools"
    if ($LASTEXITCODE -ne 0) { throw "Gradle terminou com erro (codigo $LASTEXITCODE)." }
}

switch ($Comando) {
    "up" {
        Garantir-Env
        docker compose up -d --build
        if ($LASTEXITCODE -ne 0) { throw "docker compose up falhou." }
        Write-Host ""
        Write-Host "Aplicacao:  http://localhost:8080"
        Write-Host "Mailpit:    http://localhost:8025"
        Write-Host "Banco:      127.0.0.1:5432 (usuario e senha em .env)"
    }
    "down" {
        docker compose down
    }
    "logs" {
        $servico = if ($Resto) { $Resto[0] } else { "app" }
        docker compose logs -f $servico
    }
    "build" {
        Garantir-Env
        Invoke-Gradle "build --no-daemon"
    }
    "test" {
        Garantir-Env
        Invoke-Gradle "test --no-daemon"
    }
    "format" {
        Garantir-Env
        Invoke-Gradle "spotlessApply --no-daemon"
    }
    "gradle" {
        Garantir-Env
        Invoke-Gradle (($Resto + "--no-daemon") -join " ")
    }
    "psql" {
        Garantir-Env
        docker compose exec db sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB"'
    }
    "espelho-auth" {
        Garantir-Env
        docker compose run --rm -p 8888:8888 ferramentas sh -c "chmod +x gradlew && ./gradlew executarEspelhoCli --args=auth --no-daemon --project-cache-dir /gradle-cache/project-tools"
        if ($LASTEXITCODE -ne 0) { throw "Autorizacao do espelho terminou com erro (codigo $LASTEXITCODE)." }
    }
    "espelho-diagnostico" {
        Garantir-Env
        docker compose run --rm ferramentas sh -c "chmod +x gradlew && ./gradlew executarEspelhoCli --args=diagnostico --no-daemon --project-cache-dir /gradle-cache/project-tools"
        if ($LASTEXITCODE -ne 0) { throw "Diagnostico do espelho terminou com erro (codigo $LASTEXITCODE)." }
    }
    default {
        Write-Host "Comandos: up, down, logs, build, test, format, gradle <args>, psql, espelho-auth, espelho-diagnostico"
    }
}
