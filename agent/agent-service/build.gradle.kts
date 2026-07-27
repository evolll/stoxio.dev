plugins {
    id("stoxio.jpa-conventions")
}
dependencies {
    api(project(":agent:agent-api"))
    api(project(":network"))
    api(project(":config:config-api"))
    api(project(":common-data"))
    api(project(":market:market-api"))
    api(project(":portfolio:portfolio-api"))
    api(project(":recommendation:recommendation-api"))
    api(project(":user:user-api"))
    implementation(project(":job:job-api"))

    implementation(libs.bundles.langchain4j)
    implementation(libs.langchain4j.skills)
    implementation(libs.caffeine)
    implementation(libs.jsoup)
    implementation("tools.jackson.module:jackson-module-kotlin")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-web")
}
