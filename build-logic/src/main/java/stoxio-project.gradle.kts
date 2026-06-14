group = "com.lamprism.stoxio"
version = "2.0.0-SNAPSHOT"

val ci: Boolean = "true".equals(System.getProperty("ci"), ignoreCase = true) ||
        "true".equals(System.getenv("CI"), ignoreCase = true)

if (ci) {
    val commitIdAbbrev = providers.exec {
        commandLine("git", "rev-parse", "--short", "HEAD")
    }.standardOutput.asText.get().trim()
    version = "$version-$commitIdAbbrev"
}
