plugins {
    id("stoxio.jpa-conventions")
}
dependencies {
    api(project(":portfolio:portfolio-api"))
    api(project(":common-data"))
    implementation(project(":job:job-api"))
    implementation(project(":user:user-api"))
}
