plugins {
    id("stoxio.jpa-conventions")
}

dependencies {
    api(project(":job:job-api"))
    api(project(":common-data"))

    implementation("tools.jackson.module:jackson-module-kotlin")
}
