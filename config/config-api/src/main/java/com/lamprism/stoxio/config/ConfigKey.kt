package com.lamprism.stoxio.config

/**
 * A typed configuration key pairing a dotted name with its [ConfigType].
 *
 * @author RollW
 */
data class ConfigKey<T, V>(
    val name: String,
    val type: ConfigType<T, V>,
) {
    companion object {
        @JvmStatic
        fun ofString(name: String): ConfigKey<String, String> = ConfigKey(name, ConfigType.STRING)

        @JvmStatic
        fun ofInt(name: String): ConfigKey<Int, String> = ConfigKey(name, ConfigType.INT)

        @JvmStatic
        fun ofLong(name: String): ConfigKey<Long, String> = ConfigKey(name, ConfigType.LONG)

        @JvmStatic
        fun ofFloat(name: String): ConfigKey<Float, String> = ConfigKey(name, ConfigType.FLOAT)

        @JvmStatic
        fun ofDouble(name: String): ConfigKey<Double, String> = ConfigKey(name, ConfigType.DOUBLE)

        @JvmStatic
        fun ofBoolean(name: String): ConfigKey<Boolean, String> = ConfigKey(name, ConfigType.BOOLEAN)

        @JvmStatic
        fun ofStringSet(name: String): ConfigKey<Set<String>, String> = ConfigKey(name, ConfigType.STRING_SET)
    }
}
