import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption

plugins {
	java
	jacoco
	alias(libs.plugins.spring.boot)
	alias(libs.plugins.spring.dependency.management)
	alias(libs.plugins.spotless)
}

group = "br.com.condominio"
version = "0.1.0-SNAPSHOT"

java {
	toolchain {
		languageVersion = JavaLanguageVersion.of(25)
	}
}

repositories {
	mavenCentral()
}

dependencies {
	// Web e telas
	implementation("org.springframework.boot:spring-boot-starter-webmvc")
	implementation("org.springframework.boot:spring-boot-starter-thymeleaf")
	implementation(libs.thymeleaf.layout.dialect)
	implementation("org.thymeleaf.extras:thymeleaf-extras-springsecurity6")
	implementation("org.springframework.boot:spring-boot-starter-validation")

	// Segurança e acesso (FIN-074 a FIN-079): login por e-mail/senha (BCrypt) e Google OAuth2 opcional.
	implementation("org.springframework.boot:spring-boot-starter-security")
	implementation("org.springframework.boot:spring-boot-starter-oauth2-client")

	// Dados
	implementation("org.springframework.boot:spring-boot-starter-data-jpa")
	implementation("org.hibernate.orm:hibernate-envers")
	implementation("org.springframework.boot:spring-boot-starter-flyway")
	implementation("org.flywaydb:flyway-database-postgresql")
	runtimeOnly("org.postgresql:postgresql")

	// E-mail e operação
	implementation("org.springframework.boot:spring-boot-starter-mail")
	implementation("org.springframework.boot:spring-boot-starter-actuator")

	// Espelho na planilha Google (FIN-081): só OAuth2, chamadas REST via RestClient do Spring.
	implementation(libs.google.auth.library.oauth2.http)

	// Geração do PDF da prestação de contas mensal a partir de template Thymeleaf (FIN-066).
	implementation(libs.openhtmltopdf.pdfbox)

	// Armazenamento S3-compatível em produção (FIN-069), enxuto com UrlConnectionHttpClient.
	implementation(libs.aws.s3) {
		exclude(group = "software.amazon.awssdk", module = "apache-client")
		exclude(group = "software.amazon.awssdk", module = "netty-nio-client")
	}
	implementation(libs.aws.url.connection.client)

	developmentOnly("org.springframework.boot:spring-boot-devtools")

	// Testes
	testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
	testImplementation("org.springframework.boot:spring-boot-starter-security-test")
	testImplementation("org.springframework.boot:spring-boot-starter-data-jpa-test")
	testImplementation("org.springframework.boot:spring-boot-starter-flyway-test")
	testImplementation("org.springframework.boot:spring-boot-starter-thymeleaf-test")
	testImplementation("org.springframework.boot:spring-boot-starter-validation-test")
	testImplementation("org.springframework.boot:spring-boot-starter-mail-test")
	testImplementation("org.springframework.boot:spring-boot-starter-actuator-test")
	testImplementation("org.springframework.boot:spring-boot-testcontainers")
	testImplementation("org.testcontainers:testcontainers-junit-jupiter")
	testImplementation("org.testcontainers:testcontainers-postgresql")
	testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<Test> {
	useJUnitPlatform()
	finalizedBy(tasks.jacocoTestReport)
}

// Formatação: google-java-format. `check` roda spotlessCheck; `.\dev.ps1 format` corrige.
spotless {
	java {
		target("src/**/*.java")
		googleJavaFormat(libs.versions.googleJavaFormat.get())
	}
}

// Cobertura: relatório em build/reports/jacoco. Regra de 80% ativa a partir da fase 2 (FIN-025).
val exigirCoberturaServicos = true

jacoco {
	toolVersion = libs.versions.jacoco.get()
}

tasks.jacocoTestReport {
	reports {
		html.required.set(true)
		xml.required.set(true)
	}
}

tasks.jacocoTestCoverageVerification {
	if (exigirCoberturaServicos) {
		violationRules {
			rule {
				element = "CLASS"
				includes = listOf(
					"br.com.condominio.financeiro.**.*Service",
					"br.com.condominio.financeiro.despesa.regras.*",
					"br.com.condominio.financeiro.alerta.Regra*",
				)
				limit {
					counter = "LINE"
					minimum = "0.80".toBigDecimal()
				}
			}
		}
	}
}

tasks.check {
	dependsOn(tasks.jacocoTestCoverageVerification)
}

// Só o jar executável do Boot; sem o jar "plain" (a imagem de produção copia build/libs/*.jar).
tasks.jar {
	enabled = false
}

// Desenvolvimento: o bootRun lê templates e estáticos direto de src/, para que uma edição
// apareça no próximo request sem reiniciar (o contêiner app monta o código do Windows).
tasks.named<org.springframework.boot.gradle.tasks.run.BootRun>("bootRun") {
	sourceResources(sourceSets.main.get())
}

// Tailwind CSS standalone (sem Node). O executável é baixado uma vez para tools/ (fora do Git).
val tailwindVersao = libs.versions.tailwindcss.get()
val tailwindArquivo: String = run {
	val so = System.getProperty("os.name").lowercase()
	val arquitetura = System.getProperty("os.arch").lowercase()
	when {
		so.contains("win") -> "tailwindcss-windows-x64.exe"
		so.contains("linux") && (arquitetura == "aarch64" || arquitetura == "arm64") -> "tailwindcss-linux-arm64"
		so.contains("linux") -> "tailwindcss-linux-x64"
		else -> error("Sem Tailwind standalone configurado para $so/$arquitetura")
	}
}
val tailwindBinario = layout.projectDirectory.file("tools/tailwindcss-$tailwindVersao")
val tailwindEntrada = layout.projectDirectory.file("src/main/tailwind/app.css")
val tailwindSaida = layout.buildDirectory.dir("generated/tailwind")

val baixarTailwind = tasks.register("baixarTailwind") {
	outputs.file(tailwindBinario)
	doLast {
		val arquivo = tailwindBinario.asFile
		arquivo.parentFile.mkdirs()
		val url = URI("https://github.com/tailwindlabs/tailwindcss/releases/download/v$tailwindVersao/$tailwindArquivo").toURL()
		url.openStream().use { entrada ->
			Files.copy(entrada, arquivo.toPath(), StandardCopyOption.REPLACE_EXISTING)
		}
		arquivo.setExecutable(true)
	}
}

// Gera build/generated/tailwind/static/css/app.css, incluído nos recursos e no processResources.
val gerarCss = tasks.register<Exec>("gerarCss") {
	dependsOn(baixarTailwind)
	outputs.upToDateWhen { false }
	commandLine(
		tailwindBinario.asFile.absolutePath,
		"-i", tailwindEntrada.asFile.absolutePath,
		"-o", tailwindSaida.get().asFile.resolve("static/css/app.css").absolutePath,
		"--minify",
	)
}

sourceSets.main {
	resources.srcDir(tailwindSaida)
}

tasks.processResources {
	dependsOn(gerarCss)
}

// Ferramenta CLI do espelho Google (FIN-081): roda em ferramentas sem subir servidor web nem banco.
tasks.register<JavaExec>("executarEspelhoCli") {
	group = "application"
	description = "Executa autorização OAuth (auth) ou diagnóstico da planilha (diagnostico)."
	classpath = sourceSets.main.get().runtimeClasspath
	mainClass.set("br.com.condominio.financeiro.espelho.EspelhoCli")
}
