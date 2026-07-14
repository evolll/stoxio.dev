plugins {
    id("stoxio.jpa-conventions")
}

dependencies {
    api(project(":recommendation:recommendation-api"))
    implementation(project(":common-data"))
    implementation(project(":job:job-api"))
    implementation(project(":market:market-api"))
}
