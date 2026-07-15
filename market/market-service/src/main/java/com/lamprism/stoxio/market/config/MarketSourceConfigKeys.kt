package com.lamprism.stoxio.market.config

import com.lamprism.stoxio.config.AttributedConfigSpecification
import com.lamprism.stoxio.config.ConfigKey
import com.lamprism.stoxio.config.ConfigSpecificationBuilder
import com.lamprism.stoxio.config.ConfigSpecificationSupplier
import org.springframework.stereotype.Component

/**
 * Configuration items for the overseas data sources contributed to the aggregated config system.
 *
 * The keys are deliberately credential-and-toggle only: a source that needs an API key advertises
 * support through its collector's supportsQuote/supportsCandles, which return false when the key is
 * blank, so an unconfigured source is skipped by price-data routing without raising an error. An
 * operator can paste a key at runtime to light the source up without a restart.
 *
 * @author RollW
 */
@Component
object MarketSourceConfigKeys : ConfigSpecificationSupplier {

    override val specifications: List<AttributedConfigSpecification<*, *>>
        get() = SPECIFICATIONS

    const val DEFAULT_BLANK = ""
    const val DEFAULT_OVERSEAS_ENABLED = true
    const val DEFAULT_FUND_CATALOG_CACHE_FILE = "data/market/fund/fundcode_search.js"

    /**
     * FinnHub API key. Blank by default, which leaves the FinnHub collectors disabled until an admin
     * configures a key from the free tier at finnhub.io.
     */
    @JvmField
    val FINNHUB_API_KEY: AttributedConfigSpecification<String, String> =
        ConfigSpecificationBuilder(ConfigKey.ofString("market.source.finnhub.api-key"))
            .defaultValue(DEFAULT_BLANK)
            .description("FinnHub API key; blank disables the FinnHub quote, classification and news sources")
            .build()

    /**
     * Master switch for the overseas (non-domestic) sources. When false the keyless overseas
     * collectors (Yahoo, Stooq, Google News) stand down too, so the platform can fall back to the
     * domestic sources only without unsetting individual keys.
     */
    @JvmField
    val OVERSEAS_ENABLED: AttributedConfigSpecification<Boolean, String> =
        ConfigSpecificationBuilder(ConfigKey.ofBoolean("market.source.overseas.enabled"))
            .defaultValue(DEFAULT_OVERSEAS_ENABLED)
            .description("Master switch for overseas data, news and social sources")
            .build()

    /**
     * Contact User-Agent sent on every SEC EDGAR request. The SEC blocks requests without a
     * descriptive User-Agent, so the SEC collector stays disabled until an operator sets a real
     * contact string here (for example "Stoxio contact@example.com").
     */
    @JvmField
    val SEC_USER_AGENT: AttributedConfigSpecification<String, String> =
        ConfigSpecificationBuilder(ConfigKey.ofString("market.source.sec.user-agent"))
            .defaultValue(DEFAULT_BLANK)
            .description("Contact User-Agent for SEC EDGAR requests; blank disables the SEC source")
            .build()

    /**
     * FRED (St. Louis Fed) API key. Blank by default, which leaves the US macro collector disabled
     * until an admin configures a free key from fredaccount.stlouisfed.org.
     */
    @JvmField
    val FRED_API_KEY: AttributedConfigSpecification<String, String> =
        ConfigSpecificationBuilder(ConfigKey.ofString("market.source.fred.api-key"))
            .defaultValue(DEFAULT_BLANK)
            .description("FRED API key; blank disables the US macroeconomic source")
            .build()

    /**
     * Alpha Vantage API key. Blank by default, which leaves the Alpha Vantage corporate action
     * collector disabled until an operator configures a key.
     */
    @JvmField
    val ALPHA_VANTAGE_API_KEY: AttributedConfigSpecification<String, String> =
        ConfigSpecificationBuilder(ConfigKey.ofString("market.source.alphavantage.api-key"))
            .defaultValue(DEFAULT_BLANK)
            .description("Alpha Vantage API key; blank disables the Alpha Vantage corporate action source")
            .build()

    /**
     * Local file cache for EastMoney's full fund catalog. The catalog is used as a fund type signal,
     * so keeping the latest body on disk preserves fund resolution across restarts and brief upstream
     * failures.
     */
    @JvmField
    val FUND_CATALOG_CACHE_FILE: AttributedConfigSpecification<String, String> =
        ConfigSpecificationBuilder(ConfigKey.ofString("market.source.fund.catalog-cache-file"))
            .defaultValue(DEFAULT_FUND_CATALOG_CACHE_FILE)
            .description("Local file cache path for EastMoney fundcode_search.js")
            .build()

    private val SPECIFICATIONS: List<AttributedConfigSpecification<*, *>> =
        listOf(
            FINNHUB_API_KEY,
            OVERSEAS_ENABLED,
            SEC_USER_AGENT,
            FRED_API_KEY,
            ALPHA_VANTAGE_API_KEY,
            FUND_CATALOG_CACHE_FILE,
        )
}
