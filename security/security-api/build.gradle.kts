plugins {
    id("stoxio.java-conventions")
}

dependencies {
    api(project(":common"))
    api(project(":config:config-api"))
    api(project(":user:user-api"))
    api(libs.rollw.web.common.core)
    api(libs.seancfoley.ipaddress)
    api("org.springframework.security:spring-security-core")
    api("jakarta.servlet:jakarta.servlet-api")
    api("org.springframework:spring-web")
    api(libs.bouncycastle.pkix)
    api(libs.bouncycastle.prov)
}
