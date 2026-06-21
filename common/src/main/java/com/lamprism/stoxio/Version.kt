package com.lamprism.stoxio

/**
 * @author RollW
 */
object Version {
    const val VERSION = BuildConfig.VERSION
    const val GIT = "https://github.com/lamprism/stoxio"
    const val BUILD_TIME = BuildConfig.BUILD_TIME
    const val GIT_COMMIT_TIME = BuildConfig.COMMIT_TIME
    const val GIT_COMMIT_ID_ABBREV = BuildConfig.COMMIT_ID_ABBREV
    const val BUILD_JAVA_VERSION = BuildConfig.JAVA_VERSION

    @JvmField
    val JAVA_VERSION: String? = System.getProperty("java.version")

    @JvmField
    val JAVA_RUNTIME_NAME: String? = System.getProperty("java.runtime.name")

    @JvmField
    val JAVA_RUNTIME_VERSION: String? = System.getProperty("java.runtime.version")

    @JvmField
    val JAVA_VM_NAME: String? = System.getProperty("java.vm.name")

    @JvmField
    val JAVA_VM_VERSION: String? = System.getProperty("java.vm.version")

    @JvmStatic
    fun formatVersion(): String = buildString {
        appendLine("Stoxio version $VERSION")
        appendLine(GIT)
        appendLine("=======================")
        appendLine("Built at      : $BUILD_TIME with java version $BUILD_JAVA_VERSION")
        appendLine("From commit at: $GIT_COMMIT_TIME ($GIT_COMMIT_ID_ABBREV)")
        appendLine("Running on    : java version \"$JAVA_VERSION\"")
        appendLine("                $JAVA_RUNTIME_NAME (build $JAVA_RUNTIME_VERSION)")
        appendLine("                $JAVA_VM_NAME (build $JAVA_VM_VERSION)")
        appendLine("=======================")
        appendLine("Powered by Stoxio")
    }
}
