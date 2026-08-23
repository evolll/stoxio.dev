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

tasks.register<JavaExec>("tlsProbe") {
    group = "verification"
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("com.lamprism.stoxio.network.tls.ExternalHttpTlsProbeMain")
    args(providers.gradleProperty("tlsProbeTarget").getOrElse("https://example.com/"))
    providers.gradleProperty("tlsProbeProxy").orNull?.let { proxy -> args(proxy) }
    systemProperty("tlsProbeInsecure", providers.gradleProperty("tlsProbeInsecure").getOrElse("false"))
}
