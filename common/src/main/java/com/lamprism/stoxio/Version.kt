package com.lamprism.stoxio

/**
 * @author RollW
 */
object Version {
    const val VERSION = "1.0.0"
    const val GIT = "https://github.com/stoxio/stoxio"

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
        appendLine("Running on    : java version \"$JAVA_VERSION\"")
        appendLine("                $JAVA_RUNTIME_NAME (build $JAVA_RUNTIME_VERSION)")
        appendLine("                $JAVA_VM_NAME (build $JAVA_VM_VERSION)")
        appendLine("=======================")
    }
}
