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
	implementation("org.springframework.boot:spring-boot-starter-validation")

	// Dados
	implementation("org.springframework.boot:spring-boot-starter-data-jpa")
	implementation("org.hibernate.orm:hibernate-envers")
	implementation("org.springframework.boot:spring-boot-starter-flyway")
	implementation("org.flywaydb:flyway-database-postgresql")
	runtimeOnly("org.postgresql:postgresql")

	// E-mail e operação
	implementation("org.springframework.boot:spring-boot-starter-mail")
	implementation("org.springframework.boot:spring-boot-starter-actuator")

	developmentOnly("org.springframework.boot:spring-boot-devtools")

	// Testes
	testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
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

// Cobertura: relatório em build/reports/jacoco. A regra de 80% nos pacotes ..service e ..regra
// começa a valer na fase 2 (FIN-025); até lá a verificação roda ligada ao check, sem regra.
val exigirCoberturaServicos = false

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
				includes = listOf("br.com.condominio.financeiro.**.service.*", "br.com.condominio.financeiro.**.regra.*")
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
