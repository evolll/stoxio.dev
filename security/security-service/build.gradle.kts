plugins {
    id("stoxio.jpa-conventions")
}

dependencies {
    api(project(":security:security-api"))
    api(project(":user:user-service"))
    api(project(":common-data"))
    api(project(":config:config-api"))
    api(project(":push:push-api"))
    implementation(libs.bundles.jjwt)
    api("org.springframework.boot:spring-boot-starter-security")
    api("org.springframework.boot:spring-boot-starter-web")
}
