package com.lamprism.stoxio.recommendation.capacity

import com.lamprism.stoxio.config.ConfigProvider
import jakarta.persistence.EntityManager
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.atomic.AtomicReference
import org.springframework.stereotype.Component

/**
 * Calculates capacity from PostgreSQL size and observable database-host disk headroom.
 *
 * @author RollW
 */
@Component
class RecommendationCapacityGuardImpl(
    private val entityManager: EntityManager,
    private val configProvider: ConfigProvider,
) : RecommendationCapacityGuard {

    private val currentDatabaseStatus = AtomicReference(RecommendationCapacityStatus.NORMAL)
    private val currentDiskStatus = AtomicReference(RecommendationCapacityStatus.NORMAL)

    override fun snapshot(): RecommendationCapacitySnapshot {
        val settings = settings()
        val databaseBytes = databaseSize()
        val databaseStatus = applyDatabaseHysteresis(currentDatabaseStatus.get(), databaseBytes, settings)
        currentDatabaseStatus.set(databaseStatus)
        val disk = diskProbe(settings.diskProbePath)
        val diskStatus = when (disk.status) {
            RecommendationDiskProbeStatus.AVAILABLE -> applyDiskHysteresis(
                currentDiskStatus.get(),
                requireNotNull(disk.availableBytes),
                settings,
            )

            RecommendationDiskProbeStatus.CONFIGURED_PATH_INVALID -> RecommendationCapacityStatus.CRITICAL
            RecommendationDiskProbeStatus.AUTO_UNAVAILABLE -> currentDiskStatus.get()
        }
        currentDiskStatus.set(diskStatus)
        return RecommendationCapacitySnapshot(
            databaseBytes = databaseBytes,
            availableDiskBytes = disk.availableBytes,
            diskProbePath = disk.path,
            diskProbeStatus = disk.status,
            status = maxOf(databaseStatus, diskStatus),
        )
    }

    private fun databaseSize(): Long {
        val value = entityManager.createNativeQuery(DATABASE_SIZE_SQL).singleResult
        return (value as Number).toLong()
    }

    private fun diskProbe(configuredProbePath: String): DiskProbe {
        val configured = configuredProbePath.trim()
        if (configured.isNotEmpty()) {
            return measureConfiguredPath(configured)
        }
        val dataDirectory = runCatching {
            entityManager.createNativeQuery(DATA_DIRECTORY_SQL).singleResult as String
        }.getOrNull() ?: return DiskProbe(status = RecommendationDiskProbeStatus.AUTO_UNAVAILABLE)
        val path = existingPath(dataDirectory)
            ?: return DiskProbe(path = dataDirectory, status = RecommendationDiskProbeStatus.AUTO_UNAVAILABLE)
        return runCatching {
            DiskProbe(
                path = path.toString(),
                availableBytes = Files.getFileStore(path).usableSpace,
                status = RecommendationDiskProbeStatus.AVAILABLE,
            )
        }.getOrElse {
            DiskProbe(path = path.toString(), status = RecommendationDiskProbeStatus.AUTO_UNAVAILABLE)
        }
    }

    private fun measureConfiguredPath(configuredPath: String): DiskProbe {
        val path = existingPath(configuredPath)
            ?: return DiskProbe(
                path = configuredPath,
                status = RecommendationDiskProbeStatus.CONFIGURED_PATH_INVALID,
            )
        return runCatching {
            DiskProbe(
                path = path.toString(),
                availableBytes = Files.getFileStore(path).usableSpace,
                status = RecommendationDiskProbeStatus.AVAILABLE,
            )
        }.getOrElse {
            DiskProbe(
                path = path.toString(),
                status = RecommendationDiskProbeStatus.CONFIGURED_PATH_INVALID,
            )
        }
    }

    private fun existingPath(value: String): Path? {
        return runCatching { Path.of(value).toAbsolutePath().normalize() }
            .getOrNull()
            ?.takeIf(Files::exists)
    }

    private fun applyDatabaseHysteresis(
        previousStatus: RecommendationCapacityStatus,
        databaseBytes: Long,
        settings: CapacitySettings,
    ): RecommendationCapacityStatus {
        val enteredStatus = enteredStatus(databaseBytes, settings)
        val retainedStatus = when (previousStatus) {
            RecommendationCapacityStatus.NORMAL -> RecommendationCapacityStatus.NORMAL
            RecommendationCapacityStatus.WARNING -> {
                if (databaseBytes >= exitThreshold(settings.warningBytes)) {
                    previousStatus
                } else {
                    RecommendationCapacityStatus.NORMAL
                }
            }

            RecommendationCapacityStatus.PROTECTION -> {
                if (databaseBytes >= exitThreshold(settings.protectionBytes)) previousStatus else enteredStatus
            }

            RecommendationCapacityStatus.CRITICAL -> {
                if (databaseBytes >= exitThreshold(settings.criticalBytes)) previousStatus else enteredStatus
            }
        }
        return maxOf(enteredStatus, retainedStatus)
    }

    private fun applyDiskHysteresis(
        previousStatus: RecommendationCapacityStatus,
        availableBytes: Long,
        settings: CapacitySettings,
    ): RecommendationCapacityStatus {
        val enteredStatus = enteredDiskStatus(availableBytes, settings)
        val retainedStatus = when (previousStatus) {
            RecommendationCapacityStatus.NORMAL -> RecommendationCapacityStatus.NORMAL
            RecommendationCapacityStatus.WARNING -> {
                if (availableBytes <= diskExitThreshold(settings.diskWarningAvailableBytes)) {
                    previousStatus
                } else {
                    RecommendationCapacityStatus.NORMAL
                }
            }

            RecommendationCapacityStatus.PROTECTION -> {
                if (availableBytes <= diskExitThreshold(settings.diskProtectionAvailableBytes)) {
                    previousStatus
                } else {
                    enteredStatus
                }
            }

            RecommendationCapacityStatus.CRITICAL -> {
                if (availableBytes <= diskExitThreshold(settings.diskCriticalAvailableBytes)) {
                    previousStatus
                } else {
                    enteredStatus
                }
            }
        }
        return maxOf(enteredStatus, retainedStatus)
    }

    private fun enteredStatus(databaseBytes: Long, settings: CapacitySettings): RecommendationCapacityStatus = when {
        databaseBytes >= settings.criticalBytes -> RecommendationCapacityStatus.CRITICAL
        databaseBytes >= settings.protectionBytes -> RecommendationCapacityStatus.PROTECTION
        databaseBytes >= settings.warningBytes -> RecommendationCapacityStatus.WARNING
        else -> RecommendationCapacityStatus.NORMAL
    }

    private fun enteredDiskStatus(
        availableBytes: Long,
        settings: CapacitySettings,
    ): RecommendationCapacityStatus = when {
        availableBytes <= settings.diskCriticalAvailableBytes -> RecommendationCapacityStatus.CRITICAL
        availableBytes <= settings.diskProtectionAvailableBytes -> RecommendationCapacityStatus.PROTECTION
        availableBytes <= settings.diskWarningAvailableBytes -> RecommendationCapacityStatus.WARNING
        else -> RecommendationCapacityStatus.NORMAL
    }

    private fun settings(): CapacitySettings {
        val settings = CapacitySettings(
            warningBytes = configProvider[
                RecommendationCapacityConfigKeys.WARNING_BYTES,
                RecommendationCapacityConfigKeys.DEFAULT_WARNING_BYTES,
            ],
            protectionBytes = configProvider[
                RecommendationCapacityConfigKeys.PROTECTION_BYTES,
                RecommendationCapacityConfigKeys.DEFAULT_PROTECTION_BYTES,
            ],
            criticalBytes = configProvider[
                RecommendationCapacityConfigKeys.CRITICAL_BYTES,
                RecommendationCapacityConfigKeys.DEFAULT_CRITICAL_BYTES,
            ],
            diskProbePath = configProvider[
                RecommendationCapacityConfigKeys.DISK_PROBE_PATH,
                RecommendationCapacityConfigKeys.DEFAULT_DISK_PROBE_PATH,
            ],
            diskWarningAvailableBytes = configProvider[
                RecommendationCapacityConfigKeys.DISK_WARNING_AVAILABLE_BYTES,
                RecommendationCapacityConfigKeys.DEFAULT_DISK_WARNING_AVAILABLE_BYTES,
            ],
            diskProtectionAvailableBytes = configProvider[
                RecommendationCapacityConfigKeys.DISK_PROTECTION_AVAILABLE_BYTES,
                RecommendationCapacityConfigKeys.DEFAULT_DISK_PROTECTION_AVAILABLE_BYTES,
            ],
            diskCriticalAvailableBytes = configProvider[
                RecommendationCapacityConfigKeys.DISK_CRITICAL_AVAILABLE_BYTES,
                RecommendationCapacityConfigKeys.DEFAULT_DISK_CRITICAL_AVAILABLE_BYTES,
            ],
        )
        require(
            settings.warningBytes > 0 &&
                    settings.warningBytes < settings.protectionBytes &&
                    settings.protectionBytes < settings.criticalBytes,
        ) {
            "Recommendation capacity thresholds must be positive and strictly increasing."
        }
        require(
            settings.diskCriticalAvailableBytes > 0 &&
                    settings.diskCriticalAvailableBytes < settings.diskProtectionAvailableBytes &&
                    settings.diskProtectionAvailableBytes < settings.diskWarningAvailableBytes,
        ) {
            "Recommendation disk thresholds must be positive and strictly decreasing in severity."
        }
        return settings
    }

    private fun exitThreshold(enterThreshold: Long): Long {
        return (enterThreshold * HYSTERESIS_PERCENT) / 100
    }

    private fun diskExitThreshold(enterThreshold: Long): Long {
        return (enterThreshold * DISK_HYSTERESIS_PERCENT) / 100
    }

    private data class DiskProbe(
        val path: String? = null,
        val availableBytes: Long? = null,
        val status: RecommendationDiskProbeStatus,
    )

    private data class CapacitySettings(
        val warningBytes: Long,
        val protectionBytes: Long,
        val criticalBytes: Long,
        val diskProbePath: String,
        val diskWarningAvailableBytes: Long,
        val diskProtectionAvailableBytes: Long,
        val diskCriticalAvailableBytes: Long,
    )

    companion object {
        private const val DATABASE_SIZE_SQL = "SELECT pg_database_size(current_database())"
        private const val DATA_DIRECTORY_SQL = "SELECT current_setting('data_directory')"
        private const val HYSTERESIS_PERCENT = 90L
        private const val DISK_HYSTERESIS_PERCENT = 110L
    }
}
