import org.apache.tools.ant.taskdefs.condition.Os
import space.lingu.PrintVersionTask

plugins {
    id("stoxio-project")
    id("com.lamprism.stoxio.gradle.container")
}

containerImage {
    version.set(project.version.toString())
    imageName.set("stoxio")
    containerFile.set(file("Containerfile"))
    supportedArchitectures.set(listOf("amd64", "arm64"))
}

tasks.register<Tar>("package") {
    dependsOn(":server:bootJar")

    group = "distribution"
    description = "Creates a distribution package for Stoxio."

    val baseDir = "/stoxio-${version}"
    into("${baseDir}/lib") {
        from(project(":server").layout.buildDirectory.dir("libs")) {
            include("server-${version}.jar")
            rename("server-${version}.jar", "stoxio.jar")
        }
    }
    into("${baseDir}/bin") {
        from("scripts/stoxio.sh") {
            rename("stoxio.sh", "stoxio")
            filePermissions {
                unix("555")
            }
        }
    }
    into("${baseDir}/conf") {
        from("conf/stoxio.toml")
    }

    archiveFileName.set("stoxio-${version}-dist.tar.gz")
    destinationDirectory.set(layout.buildDirectory.dir("dist"))
    compression = Compression.GZIP
    outputs.upToDateWhen { false }
}

tasks.register<Exec>("buildFrontend") {
    group = "build"
    description = "Build frontend of this project."

    workingDir = file("frontend")
    val pnpm = if (Os.isFamily(Os.FAMILY_WINDOWS)) {
        "pnpm.cmd"
    } else {
        "pnpm"
    }
    commandLine = listOf(pnpm, "run", "build")
    standardOutput = System.out
    outputs.upToDateWhen { false }
}

tasks.register<Tar>("packageFrontend") {
    group = "distribution"
    description = "Creates distribution pack for the frontend."
    dependsOn("buildFrontend")

    into("stoxio-frontend") {
        from("frontend/dist")
    }

    archiveFileName.set("stoxio-frontend-${version}.tar.gz")
    destinationDirectory.set(layout.buildDirectory.dir("dist"))
    compression = Compression.GZIP
}

tasks.register<PrintVersionTask>("version") {
    group = "tool"
    description = "Displays the version of this project."
    projectVersion.set(project.version.toString())
}
