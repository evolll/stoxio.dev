plugins {
    id("stoxio.java-conventions")
}

dependencies {
    api(project(":common"))
    api(project(":config:config-api"))
    api("org.slf4j:slf4j-api")
    api("org.springframework:spring-context")
    api("org.springframework:spring-web")
    implementation(libs.guava)
    implementation(libs.bouncycastle.prov)
    implementation(libs.bouncycastle.tls)
    implementation("org.apache.httpcomponents.client5:httpclient5")
}
