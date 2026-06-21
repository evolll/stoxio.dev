import org.jetbrains.kotlin.gradle.tasks.KaptGenerateStubs
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile
import space.lingu.GenerateBuildConfigTask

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

tasks.register<GenerateBuildConfigTask>("generateBuildConfig") {
    packageName.set("com.lamprism.stoxio")
    outputDirectory.set(layout.buildDirectory)
    version.set(project.version.toString())
    workingDirectory.set(rootProject.layout.projectDirectory)
}

tasks.named<ProcessResources>("processResources") {
    dependsOn("generateBuildConfig")
}

tasks.named<KotlinCompile>("compileKotlin") {
    dependsOn("generateBuildConfig")
}

tasks.withType<KaptGenerateStubs> {
    dependsOn("generateBuildConfig")
}

sourceSets {
    main {
        java.srcDir(layout.buildDirectory.dir("generated/sources/buildconfig/java/main"))
    }
}
