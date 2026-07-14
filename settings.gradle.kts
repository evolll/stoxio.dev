dependencyResolutionManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
        mavenLocal()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "0.8.0"
}

rootProject.name = "stoxio"

includeBuild("build-logic")

include(":common")
include(":common-data")
include(":network")

include(":config")
include(":config:config-api")
include(":config:config-service")

include(":user")
include(":user:user-api")
include(":user:user-service")

include(":security")
include(":security:security-api")
include(":security:security-service")

include(":market")
include(":market:market-api")
include(":market:market-service")

include(":portfolio")
include(":portfolio:portfolio-api")
include(":portfolio:portfolio-service")

include(":recommendation")
include(":recommendation:recommendation-api")
include(":recommendation:recommendation-service")

include(":agent")
include(":agent:agent-api")
include(":agent:agent-service")

include(":job")
include(":job:job-api")
include(":job:job-service")

include(":push")
include(":push:push-api")
include(":push:notification-api")
include(":push:notification-service")

include(":server")

project(":config:config-api").projectDir = file("config/config-api")
project(":network").projectDir = file("network")
project(":config:config-service").projectDir = file("config/config-service")
project(":user:user-api").projectDir = file("user/user-api")
project(":user:user-service").projectDir = file("user/user-service")
project(":security:security-api").projectDir = file("security/security-api")
project(":security:security-service").projectDir = file("security/security-service")
project(":market:market-api").projectDir = file("market/market-api")
project(":market:market-service").projectDir = file("market/market-service")
project(":portfolio:portfolio-api").projectDir = file("portfolio/portfolio-api")
project(":portfolio:portfolio-service").projectDir = file("portfolio/portfolio-service")
project(":recommendation:recommendation-api").projectDir = file("recommendation/recommendation-api")
project(":recommendation:recommendation-service").projectDir = file("recommendation/recommendation-service")
project(":agent:agent-api").projectDir = file("agent/agent-api")
project(":agent:agent-service").projectDir = file("agent/agent-service")
project(":job:job-api").projectDir = file("job/job-api")
project(":job:job-service").projectDir = file("job/job-service")
project(":push:push-api").projectDir = file("push/push-api")
project(":push:notification-api").projectDir = file("push/notification-api")
project(":push:notification-service").projectDir = file("push/notification-service")
