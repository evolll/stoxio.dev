plugins {
    id("stoxio.java-conventions")
}
dependencies {
    api(libs.ulid.creator)
    api(libs.rollw.web.common.core)
    api(libs.guava)
    api("org.slf4j:slf4j-api")
    api("org.springframework:spring-context")
    api("com.fasterxml.jackson.core:jackson-annotations")
}
