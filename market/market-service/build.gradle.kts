plugins {
    id("stoxio.jpa-conventions")
}
dependencies {
    api(project(":market:market-api"))
    api(project(":network"))
    api(project(":config:config-api"))
    api(project(":common-data"))
    implementation(project(":job:job-api"))
    api("org.springframework.boot:spring-boot-starter-web")
    implementation("org.apache.httpcomponents.client5:httpclient5")
    implementation(libs.caffeine)
    implementation(libs.guava)
    implementation(libs.jsoup)
    implementation(libs.pdfbox)
}
