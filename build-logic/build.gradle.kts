plugins {
    `kotlin-dsl`
    `java-gradle-plugin`
}

val kotlinVersion = findProperty("kotlin.version").toString()
val springBootVersion = findProperty("spring.boot.version").toString()

dependencies {
    implementation("io.spring.gradle:dependency-management-plugin:1.1.6")
    implementation("org.springframework.boot:spring-boot-gradle-plugin:${springBootVersion}")
    implementation(kotlin("gradle-plugin", kotlinVersion))
    implementation(kotlin("allopen", kotlinVersion))
    implementation(kotlin("noarg", kotlinVersion))
}

repositories {
    mavenLocal()
    gradlePluginPortal()
    mavenCentral()
}

gradlePlugin {
    plugins {
        create("containerPlugin") {
            id = "com.lamprism.stoxio.gradle.container"
            implementationClass = "com.lamprism.stoxio.gradle.container.ContainerPlugin"
        }
    }
}
