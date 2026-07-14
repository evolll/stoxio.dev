plugins {
    id("stoxio.spring-boot-conventions")
    id("stoxio.jpa-conventions")
}
dependencies {
    implementation(project(":common"))
    implementation(project(":common-data"))
    implementation(project(":config:config-service"))
    implementation(project(":user:user-service"))
    implementation(project(":security:security-service"))
    implementation(project(":market:market-service"))
    implementation(project(":portfolio:portfolio-service"))
    implementation(project(":recommendation:recommendation-service"))
    implementation(project(":agent:agent-service"))
    implementation(project(":job:job-service"))
    implementation(project(":push:push-api"))
    implementation(project(":push:notification-service"))

    implementation(libs.rollw.web.common.spring.boot.starter)
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")

    runtimeOnly("org.postgresql:postgresql")

    implementation("org.liquibase:liquibase-core")

    implementation(libs.jackson.dataformat.toml)
    implementation("tools.jackson.module:jackson-module-kotlin")
    implementation(libs.bundles.jjwt)
    implementation(libs.picocli)
    implementation(libs.jline)
    implementation(libs.commons.lang3)
    implementation(libs.commons.text)
    implementation(libs.commons.compress)
    implementation(libs.caffeine)
    implementation("org.springframework.boot:spring-boot-starter-cache")
}

// Renders the transactional email templates (vue-email -> localized HTML) into this module's
// resources before they are packaged. The email-templates package is a separate pnpm project so its
// vue-email tooling never touches the frontend app bundle. The generated *.html_template files are
// also committed to git, so this is a convenience/refresh step: when pnpm is unavailable (e.g. a CI
// image without Node) the tasks are disabled and the committed templates are used as-is.
//
// Availability is resolved at configuration time into a plain Boolean (no script-object capture) and
// applied via the task `enabled` flag, which keeps the wiring configuration-cache safe (an onlyIf
// lambda would capture the script and break the cache).
val pnpmCommand = if (System.getProperty("os.name").lowercase().contains("win")) {
    "pnpm.cmd"
} else {
    "pnpm"
}
val emailTemplatesProjectDir = rootProject.layout.projectDirectory.dir("email-templates").asFile
val buildFrontend = providers.gradleProperty("buildFrontend")
    .map { it.toBoolean() }
    .orElse(false)
    .get()
val frontendDistDir = rootProject.layout.projectDirectory.dir("frontend/dist")
val copyPackagedFrontendResources = buildFrontend || frontendDistDir.asFile.exists()
val pnpmAvailable = try {
    providers.exec {
        commandLine(pnpmCommand, "--version")
        workingDir = emailTemplatesProjectDir
        isIgnoreExitValue = true
    }.result.get().exitValue == 0
} catch (e: Exception) {
    false
}

tasks.register<Exec>("installEmailTemplateDeps") {
    group = "build"
    description = "Installs the email-templates pnpm dependencies."
    enabled = pnpmAvailable

    workingDir = rootProject.layout.projectDirectory.dir("email-templates").asFile
    commandLine = listOf(pnpmCommand, "install", "--frozen-lockfile", "--prefer-offline")
    standardOutput = System.out

    inputs.file(rootProject.layout.projectDirectory.file("email-templates/package.json"))
    inputs.file(rootProject.layout.projectDirectory.file("email-templates/pnpm-lock.yaml"))
    outputs.dir(rootProject.layout.projectDirectory.dir("email-templates/node_modules"))
}

tasks.register<Exec>("buildEmailTemplates") {
    group = "build"
    description = "Renders the email templates into src/main/resources/email_templates via pnpm."
    dependsOn("installEmailTemplateDeps")
    enabled = pnpmAvailable

    workingDir = rootProject.layout.projectDirectory.dir("email-templates").asFile
    commandLine = listOf(pnpmCommand, "--silent", "run", "build")
    standardOutput = System.out

    // Incremental build: only re-render when the templates, copy, or build script change.
    inputs.dir(rootProject.layout.projectDirectory.dir("email-templates/emails"))
        .withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.dir(rootProject.layout.projectDirectory.dir("email-templates/scripts"))
        .withPathSensitivity(PathSensitivity.RELATIVE)
    outputs.dir(layout.projectDirectory.dir("src/main/resources/email_templates"))
}

tasks.register<Sync>("copyFrontendResources") {
    group = "build"
    description = "Copies the frontend build output into packaged backend resources."
    if (buildFrontend) {
        dependsOn(rootProject.tasks.named("buildFrontend"))
    }

    from(frontendDistDir)
    into(layout.buildDirectory.dir("generated/resources/assets"))
    includeEmptyDirs = false
    enabled = copyPackagedFrontendResources
}

sourceSets {
    main {
        resources {
            srcDir(layout.buildDirectory.dir("generated/resources"))
        }
    }
}

tasks.named("processResources") {
    dependsOn("buildEmailTemplates")
    dependsOn("copyFrontendResources")
}
