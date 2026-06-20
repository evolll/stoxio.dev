plugins {
    id("stoxio.java-conventions")
}

dependencies {
    api(project(":common"))
    api(project(":user:user-api"))
}

description = "stoxio-notification-api"
