plugins {
    id("stoxio.jpa-conventions")
}

dependencies {
    api(project(":user:user-api"))
    api(project(":common-data"))
    api(libs.bcrypt)
    api("org.springframework.security:spring-security-crypto")
    api("org.springframework:spring-context")
}
