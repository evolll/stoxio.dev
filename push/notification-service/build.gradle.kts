plugins {
    id("stoxio.jpa-conventions")
}

dependencies {
    api(project(":push:notification-api"))
    api(project(":common-data"))
}

description = "stoxio-notification-service"
