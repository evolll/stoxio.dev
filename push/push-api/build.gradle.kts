plugins {
    id("stoxio.java-conventions")
}

dependencies {
    api(project(":common"))
    api(project(":user:user-api"))
    api(project(":config:config-api"))
    api(libs.guava)
    api(libs.commons.lang3)
    api("org.springframework.boot:spring-boot-starter-mail")
}

description = "stoxio-push-api"
