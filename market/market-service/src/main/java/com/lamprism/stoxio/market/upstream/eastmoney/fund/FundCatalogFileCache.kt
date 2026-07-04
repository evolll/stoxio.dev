package com.lamprism.stoxio.market.upstream.eastmoney.fund

import com.lamprism.stoxio.config.ConfigProvider
import com.lamprism.stoxio.market.config.MarketSourceConfigKeys
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.time.Duration
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

/**
 * Local file cache for the EastMoney fund catalog body.
 *
 * @author RollW
 */
@Component
class FundCatalogFileCache(
    private val configProvider: ConfigProvider,
) {

    private val logger = LoggerFactory.getLogger(FundCatalogFileCache::class.java)

    fun readFresh(maxAge: Duration): String? {
        val path = cachePath()
        if (!Files.isRegularFile(path) || !isFresh(path, maxAge)) {
            return null
        }
        return read(path)
    }

    fun readStale(): String? {
        val path = cachePath()
        if (!Files.isRegularFile(path)) {
            return null
        }
        return read(path)
    }

    fun write(body: String) {
        if (body.isBlank()) {
            return
        }
        val path = cachePath()
        runCatching {
            path.parent?.let { Files.createDirectories(it) }
            val temporaryPath = path.resolveSibling(path.fileName.toString() + TEMPORARY_SUFFIX)
            Files.writeString(temporaryPath, body, StandardCharsets.UTF_8)
            move(temporaryPath, path)
        }.onFailure { cause ->
            logger.warn("Failed to write fund catalog file cache {}", path, cause)
        }
    }

    private fun read(path: Path): String? {
        return runCatching {
            Files.readString(path, StandardCharsets.UTF_8)
                .takeIf { it.isNotBlank() }
        }.getOrElse { cause ->
            logger.warn("Failed to read fund catalog file cache {}", path, cause)
            null
        }
    }

    private fun isFresh(path: Path, maxAge: Duration): Boolean {
        return runCatching {
            val modifiedAt = Files.getLastModifiedTime(path).toInstant()
            !modifiedAt.isBefore(Instant.now().minus(maxAge))
        }.getOrDefault(false)
    }

    private fun move(source: Path, target: Path) {
        runCatching {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        }.getOrElse {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun cachePath(): Path {
        val configured = configProvider[
            MarketSourceConfigKeys.FUND_CATALOG_CACHE_FILE,
            MarketSourceConfigKeys.DEFAULT_FUND_CATALOG_CACHE_FILE,
        ].ifBlank { MarketSourceConfigKeys.DEFAULT_FUND_CATALOG_CACHE_FILE }
        return Path.of(configured).toAbsolutePath().normalize()
    }

    companion object {
        private const val TEMPORARY_SUFFIX = ".tmp"
    }
}
