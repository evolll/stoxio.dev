plugins {
    id("stoxio-project")
    id("java")
    id("java-library")
    kotlin("jvm")
    kotlin("kapt")
    kotlin("plugin.spring")
    id("io.spring.dependency-management")
}

val kotlinVersion = findProperty("kotlin.version").toString()
val springBootVersion = findProperty("spring.boot.version").toString()

dependencyManagement {
    imports {
        mavenBom("org.springframework.boot:spring-boot-dependencies:${springBootVersion}")
    }
    dependencies {
        dependency("org.jetbrains.kotlin:kotlin-reflect:${kotlinVersion}")
        dependency("org.jetbrains.kotlin:kotlin-stdlib-jdk8:${kotlinVersion}")
        dependency("org.jetbrains.kotlin:kotlin-test:${kotlinVersion}")
    }
}

dependencies {
    implementation(kotlin("stdlib-jdk8", kotlinVersion))
    implementation(kotlin("reflect", kotlinVersion))
    testImplementation(kotlin("test", kotlinVersion))
    testImplementation("org.springframework.boot:spring-boot-starter-test")
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

kotlin {
    compilerOptions {
        freeCompilerArgs.addAll(
            "-Xjsr305=strict",
            "-Xjvm-default=all-compatibility"
        )
    }
    jvmToolchain(25)
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
    options.compilerArgs.add("-parameters")
}

tasks.withType<Javadoc> {
    options.encoding = "UTF-8"
}

tasks.withType<Test> {
    useJUnitPlatform()
}
