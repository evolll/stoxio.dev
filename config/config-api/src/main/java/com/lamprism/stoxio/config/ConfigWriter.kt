/*
 * Copyright (C) 2023-2025 RollW
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *        http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.lamprism.stoxio.config

/**
 * Write side of the configuration system. Typically only the database layer implements this.
 *
 * @author RollW
 */
interface ConfigWriter {
    /**
     * Store the raw value of the config.
     *
     * Not recommended to use this method directly, as it will not
     * check the validity of the value. Use the [ConfigSpecification]
     * version instead.
     *
     * @return appropriate [ConfigSource] if the value is stored successfully,
     * or [ConfigSource.NONE] if the value is not stored.
     */
    operator fun set(key: String, value: String?): ConfigSource

    /**
     * Store the value of the config.
     *
     * @return appropriate [ConfigSource] if the value is stored successfully,
     * or [ConfigSource.NONE] if the value is not stored.
     */
    operator fun <T, V> set(spec: ConfigSpecification<T, V>, value: T?): ConfigSource

    /**
     * Store the value of the config.
     *
     * Note: [ConfigValue.source] will be ignored.
     *
     * @return appropriate [ConfigSource] if the value is stored successfully,
     * or [ConfigSource.NONE] if the value is not stored.
     */
    fun <T, V> set(configValue: ConfigValue<T, V>): ConfigSource {
        return set(configValue.specification, configValue.value)
    }

    /**
     * Reset the config to its default value. (Remove the stored value if any)
     *
     * @return appropriate [ConfigSource] if the value is reset successfully,
     * or [ConfigSource.NONE] if the value cannot be reset (or not supported).
     */
    fun <T, V> reset(spec: ConfigSpecification<T, V>): ConfigSource

    fun supports(spec: ConfigSpecification<*, *>): Boolean {
        return supports(spec.key.name)
    }

    fun supports(key: String): Boolean
}
