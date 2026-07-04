package com.lamprism.stoxio.market.architecture

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Lightweight source-level guards for the market module architecture.
 *
 * @author RollW
 */
class MarketArchitectureGuardTest {

    @Test
    fun `legacy market collector package stays retired`() {
        val legacyCollectorRoot = marketSourceRoot()
            .resolve("com/lamprism/stoxio/market/collector")

        assertNoKotlinFiles(
            files = kotlinFiles(legacyCollectorRoot),
            message = "Do not add new code under the retired market.collector package.",
        )
    }

    @Test
    fun `profile collection package stays retired`() {
        val legacyProfileRoot = marketSourceRoot()
            .resolve("com/lamprism/stoxio/market/profile/collection")

        assertNoKotlinFiles(
            files = kotlinFiles(legacyProfileRoot),
            message = "Use market.profile.collector instead of the retired profile.collection package.",
        )
    }

    @Test
    fun `ambiguous market share package stays retired`() {
        val legacyShareRoot = marketSourceRoot()
            .resolve("com/lamprism/stoxio/market/share")

        assertNoKotlinFiles(
            files = kotlinFiles(legacyShareRoot),
            message = "Use role-specific packages such as market.upstream or market.exchange instead of market.share.",
        )
    }

    @Test
    fun `parser classes are not Spring components`() {
        val parserBeans = kotlinFiles(marketSourceRoot().resolve("com/lamprism/stoxio/market"))
            .filter { path -> path.fileName.toString().endsWith("Parser.kt") }
            .filter { path -> Files.readString(path).contains("@Component") }

        assertNoKotlinFiles(
            files = parserBeans,
            message = "Parser classes should be owned by their collector/client, not registered as Spring beans.",
        )
    }

    @Test
    fun `retired source collector filenames stay retired`() {
        val retiredNames = setOf(
            "BoardMembershipSource.kt",
            "BoardDailyCloseSource.kt",
            "FundHoldingSource.kt",
            "EastMoneyBoardMembershipSource.kt",
            "EastMoneyBoardDailyCloseSource.kt",
            "SinaBoardMembershipSource.kt",
            "EastMoneyFundHoldingSource.kt",
            "EastMoneyFundPositionSource.kt",
            "DanjuanFundHoldingSource.kt",
            "MarketCollectionStore.kt",
            "MarketCollectionStoreImpl.kt",
        )
        val retiredFiles = kotlinFiles(marketSourceRoot().resolve("com/lamprism/stoxio/market"))
            .filter { path -> path.fileName.toString() in retiredNames }

        assertNoKotlinFiles(
            files = retiredFiles,
            message = "Use Collector naming for market collection extension points.",
        )
    }

    private fun assertNoKotlinFiles(files: List<Path>, message: String) {
        assertTrue(
            files.isEmpty(),
            "$message Offenders: ${files.joinToString { path -> workspaceRoot().relativize(path).toString() }}",
        )
    }

    private fun marketSourceRoot(): Path {
        return workspaceRoot()
            .resolve("market/market-service/src/main/java")
            .toAbsolutePath()
            .normalize()
    }

    private fun workspaceRoot(): Path {
        val current = Paths.get("").toAbsolutePath().normalize()
        if (Files.exists(current.resolve("market/market-service"))) {
            return current
        }
        return current.parent ?: current
    }

    private fun kotlinFiles(root: Path): List<Path> {
        if (!Files.exists(root)) {
            return emptyList()
        }
        return Files.walk(root).use { stream ->
            stream
                .filter { path -> Files.isRegularFile(path) }
                .filter { path -> path.fileName.toString().endsWith(".kt") }
                .toList()
        }
    }
}
