package com.lamprism.stoxio.network.defense

import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import java.util.concurrent.ConcurrentHashMap
import org.springframework.stereotype.Component

/**
 * Host-policy request pacing for request-path chain runs.
 *
 * Every market client rate limiter has moved into this single step. Policies are matched in listed
 * order, so the most specific host family wins; the final wildcard policy paces unmapped article and
 * feed hosts at a conservative one second.
 *
 * @author RollW
 */
@Component
class HostRateLimitStep : DefenseStep {

    private val rateLimiters = ConcurrentHashMap<String, SourceRateLimiter>()

    override fun execute(context: DefenseContext): DefenseStepResult {
        if (context.request == null) {
            return DefenseStepResult.CONTINUE
        }
        val policy = policyFor(context.host) ?: return DefenseStepResult.CONTINUE
        limiterFor(policy).throttled { }
        return DefenseStepResult.CONTINUE
    }

    override fun order(): Int = ORDER

    private fun policyFor(host: String): RatePolicy? =
        RATE_POLICIES.firstOrNull { policy -> policy.matches(host) }

    private fun limiterFor(policy: RatePolicy): SourceRateLimiter =
        rateLimiters.computeIfAbsent(policy.name) {
            SourceRateLimiter.ofInterval(policy.minIntervalMillis, policy.jitterMillis)
        }

    private data class RatePolicy(
        val name: String,
        val hosts: List<String>,
        val minIntervalMillis: Long,
        val jitterMillis: Long,
    ) {

        fun matches(host: String): Boolean =
            hosts.any { candidate ->
                candidate == WILDCARD || host == candidate || host.endsWith(".$candidate")
            }
    }

    companion object {
        private const val ORDER = 10
        private const val WILDCARD = "*"
        private val RATE_POLICIES = listOf(
            RatePolicy("eastmoney-push2", listOf("push2.eastmoney.com", "push2his.eastmoney.com"), 200, 150),
            RatePolicy("eastmoney-emweb", listOf("emweb.securities.eastmoney.com"), 200, 150),
            RatePolicy("eastmoney-search-api", listOf("searchapi.eastmoney.com"), 500, 200),
            RatePolicy("eastmoney-datacenter", listOf("datacenter-web.eastmoney.com"), 500, 200),
            RatePolicy("eastmoney-fund", listOf("fund.eastmoney.com"), 1_000, 500),
            RatePolicy("eastmoney-fundf10", listOf("fundf10.eastmoney.com"), 500, 200),
            RatePolicy(
                "eastmoney-1234567",
                listOf("fundgz.1234567.com.cn", "h5.1234567.com.cn", "fundmobapi.eastmoney.com"),
                200,
                150,
            ),
            RatePolicy("eastmoney-news-search", listOf("search-api-web.eastmoney.com"), 1_000, 300),
            RatePolicy("tencent", listOf("qt.gtimg.cn", "proxy.finance.qq.com", "gu.qq.com"), 300, 150),
            RatePolicy("sina-hq", listOf("hq.sinajs.cn"), 500, 250),
            RatePolicy(
                "sina-finance",
                listOf("feed.mix.sina.com.cn", "finance.sina.com.cn", "stock.finance.sina.com.cn"),
                1_000,
                300,
            ),
            RatePolicy("sina-vip", listOf("vip.stock.finance.sina.com.cn"), 1_000, 500),
            RatePolicy("baidu", listOf("gushitong.baidu.com", "finance.baidu.com"), 500, 200),
            RatePolicy(
                "yahoo",
                listOf("query1.finance.yahoo.com", "fc.yahoo.com", "feeds.finance.yahoo.com", "finance.yahoo.com"),
                1_000,
                300,
            ),
            RatePolicy("stooq", listOf("stooq.com"), 2_000, 500),
            RatePolicy("coingecko", listOf("api.coingecko.com"), 2_500, 500),
            RatePolicy("dexscreener", listOf("api.dexscreener.com"), 250, 75),
            RatePolicy("sws", listOf("www.swsresearch.com"), 400, 200),
            RatePolicy("alphavantage", listOf("www.alphavantage.co", "alphavantage.co"), 15_000, 2_000),
            RatePolicy("ecb", listOf("data-api.ecb.europa.eu"), 700, 0),
            RatePolicy("erapi", listOf("open.er-api.com"), 1_000, 200),
            RatePolicy("frankfurter", listOf("api.frankfurter.app"), 1_000, 200),
            RatePolicy("danjuan", listOf("danjuanfunds.com"), 1_000, 300),
            RatePolicy("ths-fund", listOf("fund.10jqka.com.cn"), 1_000, 300),
            RatePolicy("chinabond", listOf("yield.chinabond.com.cn"), 1_000, 300),
            RatePolicy("fred", listOf("api.stlouisfed.org"), 600, 0),
            RatePolicy("jin10", listOf("datacenter-api.jin10.com"), 600, 0),
            RatePolicy("nbs", listOf("data.stats.gov.cn"), 1_000, 0),
            RatePolicy("worldbank", listOf("api.worldbank.org"), 700, 0),
            RatePolicy("cninfo", listOf("www.cninfo.com.cn", "static.cninfo.com.cn"), 1_500, 500),
            RatePolicy("google-news", listOf("news.google.com"), 2_000, 500),
            RatePolicy("gdelt", listOf("api.gdeltproject.org"), 5_000, 500),
            RatePolicy("sec-edgar", listOf("data.sec.gov", "www.sec.gov"), 120, 40),
            RatePolicy("finnhub", listOf("finnhub.io"), 1_000, 150),
            RatePolicy("xinhua", listOf("www.news.cn", "www.xinhuanet.com"), 1_000, 300),
            RatePolicy("people", listOf("people.com.cn", "finance.people.com.cn"), 1_000, 300),
            RatePolicy("default-web", listOf(WILDCARD), 1_000, 300),
        )
    }
}
