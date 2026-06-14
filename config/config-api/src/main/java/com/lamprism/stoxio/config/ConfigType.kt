package com.lamprism.stoxio.config

/**
 * Typed value tokens for configuration items. Each token pairs a raw storage type [T] with a
 * serialized form [V] so the config system can round-trip values through strings.
 *
 * @author RollW
 */
sealed class ConfigType<T, V>(val name: String) {
    data object STRING : ConfigType<String, String>("STRING")
    data object INT : ConfigType<Int, String>("INT")
    data object LONG : ConfigType<Long, String>("LONG")
    data object FLOAT : ConfigType<Float, String>("FLOAT")
    data object DOUBLE : ConfigType<Double, String>("DOUBLE")
    data object BOOLEAN : ConfigType<Boolean, String>("BOOLEAN")
    data object STRING_SET : ConfigType<Set<String>, String>("STRING_SET")
}
