plugins {
    id("stoxio.java-conventions")
}
dependencies {
    api(libs.jackson.dataformat.toml)
    api(libs.commons.text)
    api(libs.guava)
    api("org.springframework:spring-context")
}
