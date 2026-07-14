plugins {
    id("stoxio.java-conventions")
}

dependencies {
    api(project(":common"))
    api(project(":config:config-api"))
    api(project(":market:market-api"))
    api(libs.rollw.web.common.core)
    api("org.springframework.security:spring-security-core")
}
