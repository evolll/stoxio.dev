plugins {
    id("stoxio.jpa-conventions")
}
dependencies {
    api(project(":common"))
    api(libs.commons.lang3)
    api("tools.jackson.core:jackson-databind")
    api("tools.jackson.dataformat:jackson-dataformat-cbor")
    api("com.github.luben:zstd-jni:1.5.6-4")
}
