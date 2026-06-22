package com.lamprism.stoxio.market.collector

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
 * blank, so an unconfigured source is skipped by [CollectorRegistry] without raising an error. An
 * admin can paste a key at runtime to light the source up without a restart.
 *
 * @author RollW
 */
@Component
object MarketSourceConfigKeys : ConfigSpecificationSupplier {

    override val specifications: List<AttributedConfigSpecification<*, *>>
        get() = SPECIFICATIONS

    const val DEFAULT_BLANK = ""
    const val DEFAULT_OVERSEAS_ENABLED = true

    /**
     * FinnHub API key. Blank by default, which leaves the FinnHub collectors disabled until an admin
     * configures a key from the free tier at finnhub.io.
     */
    @JvmField
    val FINNHUB_API_KEY: AttributedConfigSpecification<String, String> =
        ConfigSpecificationBuilder(ConfigKey.ofString("market.source.finnhub.api-key"))
            .defaultValue(DEFAULT_BLANK)
            .description("FinnHub API key; blank disables the FinnHub quote, candle and news sources")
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

    private val SPECIFICATIONS: List<AttributedConfigSpecification<*, *>> =
        listOf(FINNHUB_API_KEY, OVERSEAS_ENABLED, SEC_USER_AGENT, FRED_API_KEY)
}
