package com.lamprism.stoxio.recommendation.capacity

import com.lamprism.stoxio.config.AttributedConfigSpecification
import com.lamprism.stoxio.config.ConfigKey
import com.lamprism.stoxio.config.ConfigSpecificationBuilder
import com.lamprism.stoxio.config.ConfigSpecificationSupplier
import org.springframework.stereotype.Component

/**
 * Runtime-configurable recommendation storage protection thresholds.
 *
 * @author RollW
 */
@Component
object RecommendationCapacityConfigKeys : ConfigSpecificationSupplier {

    const val DEFAULT_WARNING_BYTES = 10_737_418_240L
    const val DEFAULT_PROTECTION_BYTES = 15_032_385_536L
    const val DEFAULT_CRITICAL_BYTES = 19_327_352_832L
    const val DEFAULT_DISK_PROBE_PATH = ""
    const val DEFAULT_DISK_WARNING_AVAILABLE_BYTES = 5_368_709_120L
    const val DEFAULT_DISK_PROTECTION_AVAILABLE_BYTES = 3_221_225_472L
    const val DEFAULT_DISK_CRITICAL_AVAILABLE_BYTES = 1_073_741_824L

    @JvmField
    val WARNING_BYTES: AttributedConfigSpecification<Long, String> =
        ConfigSpecificationBuilder(ConfigKey.ofLong("recommendation.capacity.warning-bytes"))
            .defaultValue(DEFAULT_WARNING_BYTES)
            .description("Database size in bytes that raises a recommendation capacity warning")
            .build()

    @JvmField
    val PROTECTION_BYTES: AttributedConfigSpecification<Long, String> =
        ConfigSpecificationBuilder(ConfigKey.ofLong("recommendation.capacity.protection-bytes"))
            .defaultValue(DEFAULT_PROTECTION_BYTES)
            .description("Database size in bytes that stops recommendation refresh and evaluation jobs")
            .build()

    @JvmField
    val CRITICAL_BYTES: AttributedConfigSpecification<Long, String> =
        ConfigSpecificationBuilder(ConfigKey.ofLong("recommendation.capacity.critical-bytes"))
            .defaultValue(DEFAULT_CRITICAL_BYTES)
            .description("Database size in bytes that stops all recommendation writes")
            .build()

    @JvmField
    val DISK_PROBE_PATH: AttributedConfigSpecification<String, String> =
        ConfigSpecificationBuilder(ConfigKey.ofString("recommendation.capacity.disk-probe-path"))
            .defaultValue(DEFAULT_DISK_PROBE_PATH)
            .description("Host path used to measure database disk headroom; blank probes PostgreSQL data_directory")
            .build()

    @JvmField
    val DISK_WARNING_AVAILABLE_BYTES: AttributedConfigSpecification<Long, String> =
        ConfigSpecificationBuilder(ConfigKey.ofLong("recommendation.capacity.disk-warning-available-bytes"))
            .defaultValue(DEFAULT_DISK_WARNING_AVAILABLE_BYTES)
            .description("Available disk bytes that raise a recommendation capacity warning")
            .build()

    @JvmField
    val DISK_PROTECTION_AVAILABLE_BYTES: AttributedConfigSpecification<Long, String> =
        ConfigSpecificationBuilder(ConfigKey.ofLong("recommendation.capacity.disk-protection-available-bytes"))
            .defaultValue(DEFAULT_DISK_PROTECTION_AVAILABLE_BYTES)
            .description("Available disk bytes that stop recommendation refresh and evaluation jobs")
            .build()

    @JvmField
    val DISK_CRITICAL_AVAILABLE_BYTES: AttributedConfigSpecification<Long, String> =
        ConfigSpecificationBuilder(ConfigKey.ofLong("recommendation.capacity.disk-critical-available-bytes"))
            .defaultValue(DEFAULT_DISK_CRITICAL_AVAILABLE_BYTES)
            .description("Available disk bytes that stop all recommendation writes")
            .build()

    override val specifications: List<AttributedConfigSpecification<*, *>> = listOf(
        WARNING_BYTES,
        PROTECTION_BYTES,
        CRITICAL_BYTES,
        DISK_PROBE_PATH,
        DISK_WARNING_AVAILABLE_BYTES,
        DISK_PROTECTION_AVAILABLE_BYTES,
        DISK_CRITICAL_AVAILABLE_BYTES,
    )
}
