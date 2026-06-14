plugins {
    id("stoxio.spring-boot-conventions")
    id("stoxio.jpa-conventions")
}
dependencies {
    implementation(project(":common"))
    implementation(project(":common-data"))
    implementation(project(":config:config-service"))
    implementation(project(":user:user-service"))
    implementation(project(":security:security-service"))
    implementation(project(":market:market-service"))
    implementation(project(":portfolio:portfolio-service"))
    implementation(project(":agent:agent-service"))

    implementation(libs.rollw.web.common.spring.boot.starter)
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")

    runtimeOnly("org.postgresql:postgresql")

    implementation("org.liquibase:liquibase-core")

    implementation(libs.jackson.dataformat.toml)
    implementation("tools.jackson.module:jackson-module-kotlin")
    implementation(libs.bundles.jjwt)
    implementation(libs.picocli)
    implementation(libs.jline)
    implementation(libs.commons.lang3)
    implementation(libs.commons.text)
    implementation(libs.commons.compress)
    implementation(libs.caffeine)
    implementation("org.springframework.boot:spring-boot-starter-cache")
}
