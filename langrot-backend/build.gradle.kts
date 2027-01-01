plugins {
	java
	id("org.springframework.boot") version "4.2.1"
	id("io.spring.dependency-management") version "1.1.7"
}

group = "com.fun4l"
version = "0.0.1-SNAPSHOT"
description = "langrot backend"

java {
	toolchain {
		languageVersion = JavaLanguageVersion.of(21)
	}
}

configurations {
	compileOnly {
		extendsFrom(configurations.annotationProcessor.get())
	}
}

repositories {
	mavenCentral()
}

dependencies {
	implementation("org.springframework.boot:spring-boot-starter-data-jpa")
	implementation("org.springframework.boot:spring-boot-starter-liquibase")
	implementation("org.springframework.boot:spring-boot-starter-restclient")
	implementation("org.springframework.boot:spring-boot-starter-validation")
	implementation("org.springframework.boot:spring-boot-starter-webmvc")
	implementation("org.apache.commons:commons-compress:1.28.0")
	implementation("org.apache.pdfbox:pdfbox:3.0.8")
	implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:3.3.1")
	compileOnly("org.projectlombok:lombok")
	annotationProcessor("org.projectlombok:lombok")
	runtimeOnly("org.postgresql:postgresql")
	testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
	testImplementation("org.springframework.boot:spring-boot-testcontainers")
	testImplementation("org.testcontainers:testcontainers-postgresql")
	testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.bootJar {
	archiveFileName = "app.jar"
}

tasks.withType<Test> {
	// A test compares the rule catalog with the table in the spec.
	inputs.file("../docs/SPEC.md")
}

tasks.test {
	useJUnitPlatform { excludeTags("performance") }
}

// Measures the search with 100,000 sentences.
tasks.register<Test>("performanceTest") {
	testClassesDirs = sourceSets.test.get().output.classesDirs
	classpath = sourceSets.test.get().runtimeClasspath
	useJUnitPlatform { includeTags("performance") }
	testLogging.showStandardStreams = true
	outputs.upToDateWhen { false }
}
