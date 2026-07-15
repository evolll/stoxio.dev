plugins {
    id("stoxio.jpa-conventions")
}

dependencies {
    api(project(":recommendation:recommendation-api"))
    implementation(project(":common-data"))
    implementation(project(":config:config-api"))
    implementation(project(":job:job-api"))
    implementation(project(":market:market-api"))
    implementation(project(":portfolio:portfolio-api"))
    implementation(project(":user:user-api"))
}
