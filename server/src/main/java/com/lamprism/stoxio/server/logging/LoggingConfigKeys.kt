/*
 * Copyright (C) 2023-2026 RollW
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

package com.lamprism.stoxio.server.logging

import com.lamprism.stoxio.config.AttributedConfigSpecification
import com.lamprism.stoxio.config.ConfigKey
import com.lamprism.stoxio.config.ConfigSource
import com.lamprism.stoxio.config.ConfigSpecificationBuilder
import com.lamprism.stoxio.config.ConfigSpecificationSupplier
import org.slf4j.event.Level
import org.springframework.stereotype.Component

/**
 * Logging configuration keys that must be resolved from local sources during bootstrap.
 *
 * @author RollW
 */
@Component
object LoggingConfigKeys : ConfigSpecificationSupplier {

    const val LOGGING_PATH_CONSOLE = "[console]"
    const val LOGGING_FORMAT_TEXT = "text"
    const val LOGGING_FORMAT_JSON = "json"

    @JvmField
    val LOGGING_FILE_PATH: AttributedConfigSpecification<String, String> =
        ConfigSpecificationBuilder(ConfigKey.ofString("logging.file.path"))
            .description("The path of the log file. Set it to '[console]' to disable file logging.")
            .defaultValue("logs")
            .supportedSources(ConfigSource.LOCAL_ONLY)
            .build()

    @JvmField
    val LOGGING_FILE_MAX_SIZE: AttributedConfigSpecification<Long, String> =
        ConfigSpecificationBuilder(ConfigKey.ofLong("logging.file.max-size"))
            .description("The maximum size of one log file in bytes.")
            .defaultValue(10 * 1024 * 1024L)
            .supportedSources(ConfigSource.LOCAL_ONLY)
            .build()

    @JvmField
    val LOGGING_FILE_MAX_HISTORY: AttributedConfigSpecification<Int, String> =
        ConfigSpecificationBuilder(ConfigKey.ofInt("logging.file.max-history"))
            .description("The maximum number of archived log files to keep.")
            .defaultValue(7)
            .supportedSources(ConfigSource.LOCAL_ONLY)
            .build()

    @JvmField
    val LOGGING_FILE_TOTAL_SIZE_CAP: AttributedConfigSpecification<Long, String> =
        ConfigSpecificationBuilder(ConfigKey.ofLong("logging.file.total-size-cap"))
            .description("The total size cap of archived log files in bytes.")
            .defaultValue(1024 * 1024 * 1024L)
            .supportedSources(ConfigSource.LOCAL_ONLY)
            .build()

    @JvmField
    val LOGGING_FILE_FORMAT: AttributedConfigSpecification<String, String> =
        ConfigSpecificationBuilder(ConfigKey.ofString("logging.file.format"))
            .description("The log file format. Supported values are 'text' and 'json'.")
            .valueEntries(LOGGING_FORMAT_TEXT, LOGGING_FORMAT_JSON)
            .defaultValue(LOGGING_FORMAT_TEXT)
            .supportedSources(ConfigSource.LOCAL_ONLY)
            .build()

    @JvmField
    val LOGGING_LEVEL: AttributedConfigSpecification<Set<String>, String> =
        ConfigSpecificationBuilder(ConfigKey.ofStringSet("logging.level"))
            .description("Logging levels as logger:level entries, for example ['root:info', 'com.lamprism.stoxio:debug'].")
            .defaultValue(emptySet())
            .supportedSources(ConfigSource.LOCAL_ONLY)
            .build()

    override val specifications: List<AttributedConfigSpecification<*, *>> = listOf(
        LOGGING_FILE_PATH,
        LOGGING_FILE_MAX_SIZE,
        LOGGING_FILE_MAX_HISTORY,
        LOGGING_FILE_TOTAL_SIZE_CAP,
        LOGGING_FILE_FORMAT,
        LOGGING_LEVEL,
    )

    @JvmStatic
    fun parseLoggingLevel(level: Set<String>?): Map<String, String> {
        if (level == null) {
            return emptyMap()
        }
        val loggingLevels = HashMap<String, String>()
        for (entryGroup in level) {
            for (entry in entryGroup.split(',')) {
                val trimmed = entry.trim()
                if (trimmed.isEmpty()) {
                    continue
                }
                val separator = trimmed.indexOf(':')
                if (separator <= 0 || separator == trimmed.length - 1) {
                    throw IllegalArgumentException("Invalid logging level format '$trimmed'")
                }
                val logger = trimmed.substring(0, separator).trim()
                val configuredLevel = trimmed.substring(separator + 1).trim()
                val normalizedLevel = configuredLevel.uppercase()
                if (logger.isEmpty()) {
                    continue
                }
                if (normalizedLevel !in LEVELS) {
                    throw IllegalArgumentException(
                        "Invalid logging level '$configuredLevel' in '$trimmed', must be one of ${LEVELS.joinToString()}"
                    )
                }
                loggingLevels[logger] = configuredLevel
            }
        }
        return loggingLevels
    }

    private val LEVELS: Set<String> = Level.entries.map { it.name }.toSet()
}
