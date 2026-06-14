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
 * Configuration source priority.
 * Load order: LOCAL -> PROPERTIES -> ENVIRONMENT -> COMMAND_LINE -> DATABASE
 *
 * The next one can override the previous one.
 *
 * @author RollW
 */
enum class ConfigSource {
    /**
     * No config.
     */
    NONE,

    /**
     * Local config, load from the conf file.
     */
    LOCAL,

    /**
     * Config from system properties. System properties are passed
     * to the JVM when it starts.
     */
    PROPERTIES,

    /**
     * Config from environment variables.
     */
    ENVIRONMENT,

    /**
     * Config from command line arguments.
     */
    COMMAND_LINE,

    /**
     * Config from the database.
     */
    DATABASE,
    ;

    val priority: Int
        get() = this.ordinal

    companion object {
        @JvmField
        val VALUES: List<ConfigSource> = entries.toList()

        @JvmField
        val LOCAL_ONLY: List<ConfigSource> = listOf(LOCAL, PROPERTIES, ENVIRONMENT, COMMAND_LINE)
    }
}
