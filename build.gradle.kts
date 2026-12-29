import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    id("org.springframework.boot") version "3.5.10"
    id("io.spring.dependency-management") version "1.1.7"

    kotlin("jvm") version "2.1.0"
    kotlin("plugin.spring") version "2.1.0"
    kotlin("plugin.jpa") version "2.1.0"

    id("org.jlleitschuh.gradle.ktlint") version "12.1.2"
}

group = "weeth"
version = "0.0.1-SNAPSHOT"

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}

kotlin {
    jvmToolchain(21)
}

repositories {
    mavenCentral()
}

// 버전 변수
val springdocVersion = "2.8.15"
val jjwtVersion = "0.13.0"
val awsSdkBomVersion = "2.41.29"
val testcontainersBomVersion = "2.0.3"
val kotestVersion = "5.9.1"
val mockkVersion = "1.13.14"
val springmockkVersion = "4.0.2"
val konsistVersion = "0.17.3"
dependencies {
    // --- Kotlin ---
    implementation("org.jetbrains.kotlin:kotlin-reflect")
    implementation("com.fasterxml.jackson.module:jackson-module-kotlin")

    // --- Spring Boot ---
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-websocket")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    developmentOnly("org.springframework.boot:spring-boot-devtools")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-aop")

    // HTTP Client (RestClient 구현체) — firebase-admin 전이 의존성에 기대지 않도록 직접 선언
    implementation("org.apache.httpcomponents.client5:httpclient5")

    // Redis
    implementation("org.springframework.boot:spring-boot-starter-data-redis")

    // Cache
    implementation("org.springframework.boot:spring-boot-starter-cache")

    // Actuator + Prometheus
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    runtimeOnly("io.micrometer:micrometer-registry-prometheus")

    // Logging
    implementation("net.logstash.logback:logstash-logback-encoder:8.0")
    implementation("com.github.loki4j:loki-logback-appender:1.5.2")

    // Tracing API (runtime spans are produced by the OpenTelemetry Java Agent)
    implementation("io.opentelemetry:opentelemetry-api")

    // --- JWT ---
    implementation("io.jsonwebtoken:jjwt-api:$jjwtVersion")
    runtimeOnly("io.jsonwebtoken:jjwt-impl:$jjwtVersion")
    runtimeOnly("io.jsonwebtoken:jjwt-jackson:$jjwtVersion")

    // --- TSID ---
    implementation("io.hypersistence:hypersistence-tsid:2.1.4")

    // --- DB ---
    implementation("org.flywaydb:flyway-core")
    implementation("org.flywaydb:flyway-mysql")
    runtimeOnly("com.mysql:mysql-connector-j")

    // --- Swagger (springdoc) ---
    implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:$springdocVersion")

    // --- AWS SDK v2 (BOM) ---
    implementation(platform("software.amazon.awssdk:bom:$awsSdkBomVersion"))
    implementation("software.amazon.awssdk:s3")
    implementation("software.amazon.awssdk:sqs")

    // --- Firebase Admin SDK ---
    implementation("com.google.firebase:firebase-admin:9.8.0")

    // --- Test (starter-test는 유지하되 mockito는 제외) ---
    testImplementation("org.springframework.boot:spring-boot-starter-test") {
        exclude(group = "org.junit.vintage", module = "junit-vintage-engine")
        exclude(group = "org.mockito", module = "mockito-core")
    }

    // Kotest
    testImplementation("io.kotest:kotest-runner-junit5:$kotestVersion")
    testImplementation("io.kotest:kotest-assertions-core:$kotestVersion")
    testImplementation("io.kotest:kotest-property:$kotestVersion")
    testImplementation("io.kotest.extensions:kotest-extensions-spring:1.3.0")

    // MockK
    testImplementation("io.mockk:mockk:$mockkVersion")
    testImplementation("com.ninja-squad:springmockk:$springmockkVersion")

    // Konsist (아키텍처 규칙 테스트 — .claude/rules/architecture.md의 결정론적 게이트)
    testImplementation("com.lemonappdev:konsist:$konsistVersion")

    // Testcontainers (BOM)
    testImplementation(platform("org.testcontainers:testcontainers-bom:$testcontainersBomVersion"))
    testImplementation("org.testcontainers:junit-jupiter")
    testImplementation("org.testcontainers:mysql")
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

// Kotlin 컴파일 옵션 (Kotlin 2.x 권장 방식)
tasks.withType<KotlinCompile>().configureEach {
    compilerOptions {
        freeCompilerArgs.addAll(
            "-Xjsr305=strict",
            "-Xjvm-default=all",
        )
        jvmTarget.set(JvmTarget.JVM_21)
    }
}

tasks.test {
    // 전체 통합 테스트의 Spring/JPA 컨텍스트를 기본 512MB보다 넉넉한 고정 상한으로 실행한다.
    maxHeapSize = "1g"
    val runPerformanceTests = (findProperty("runPerformanceTests") as String?)?.toBoolean() ?: false
    systemProperty("runPerformanceTests", runPerformanceTests.toString())
    systemProperty("spring.profiles.active", "test")
    useJUnitPlatform {
        if (!runPerformanceTests) {
            excludeTags("performance")
        }
    }
}

// plain jar 파일 생성 방지 (bootJar는 그대로)
tasks.jar {
    enabled = false
}

// ktlint 설정
ktlint {
    version.set("1.8.0")
    android.set(false)
    outputToConsole.set(true)
    ignoreFailures.set(false)
}

// 프로토타입 진입점은 운영 component scan과 bootJar에 포함하지 않는다.
val prototype by sourceSets.creating {
    compileClasspath += sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().output
}
configurations[prototype.implementationConfigurationName].extendsFrom(configurations.implementation.get())
configurations[prototype.runtimeOnlyConfigurationName].extendsFrom(configurations.runtimeOnly.get())
dependencies {
    testImplementation(prototype.output)
}
tasks.register<JavaExec>("waxPrototype") {
    group = "application"
    description = "DB/Redis 없이 왁뿌볼 로컬 서버를 실행한다 (기본 포트 8087)."
    classpath = prototype.runtimeClasspath
    mainClass.set("com.weeth.prototype.wax.WaxPrototypeKt")
    javaLauncher.set(javaToolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(21)) })
    systemProperty("spring.config.name", "wax-prototype")
    args("--server.port=${project.findProperty("waxPort") ?: "8087"}", "--server.address=127.0.0.1")
}
