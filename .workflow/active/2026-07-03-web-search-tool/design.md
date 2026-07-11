# Web Search Tool Design

**Date**: 2026-07-03
**Revised**: 2026-07-11
**Status**: Implementation complete; production qualification and deferred test coverage are tracked below
**Reference**: SearXNG `6a4d5148d679eaa5508ce44499c40341a8c16b10`

---

## 1. Purpose and Scope

`web_search` is an agent-only, general web discovery capability. It complements, but never replaces,
the structured `market_*`, `news_*`, and `macro_*` tools.

The first release migrates the relevant SearXNG search model:

- Independent engine request and response adapters
- Concurrent execution with one overall deadline
- Engine suspension after classified failures
- Result normalization, de-duplication, merging, and scoring

`web_fetch_page` is available for selected public URLs. It uses separate SSRF, redirect, content-size, and
prompt-injection safeguards; it is not a general network client.

---

## 2. Architecture

```
WebSearchAdvisorTool
        |
WebSearchProvider
        |
CompositeWebSearchProvider
  |             |              |
  |             |              +-- WebSearchResultSet
  |             +-- WebSearchEngineRunner
  +-- WebSearchEngineSelector
                  |
                  +-- WebSearchEngine implementations
```

### 2.1 Responsibilities

| Type | Responsibility |
|---|---|
| `WebSearchProvider` | Narrow application boundary for a web search request |
| `CompositeWebSearchProvider` | Selects engines, runs them concurrently, and returns merged results |
| `WebSearchEngineSelector` | Selects a small, complementary set of enabled engines from locale, freshness, configuration, and health |
| `WebSearchEngineRunner` | Applies the overall deadline, source rate limiting, request execution, and failure classification |
| `WebSearchEngine` | Builds an engine-specific request and parses its response only |
| `WebSearchResultSet` | Thread-safe SearXNG-style result merge, ranking, and final truncation |

The names describe their concrete roles. The design intentionally does not introduce generic `Manager`,
`Service`, or `Coordinator` classes.

### 2.2 SearXNG Alignment

All selected engines run concurrently, rather than in a successful-source-wins fallback chain. The provider
waits only until the overall deadline. Late results are ignored. This follows SearXNG's `Search` and
`ResultContainer` model while omitting its web UI, plugins, answerers, infoboxes, and category rendering.

Each engine follows the SearXNG `request(query, params)` then `response(response)` convention. The shared
runner owns network behavior and failure handling, corresponding to SearXNG's `OnlineProcessor`.

---

## 3. Public Tool Contract

`web_search` accepts a concise query, a requested result count, and an optional freshness range. The requested
count is capped by a code policy and does not change engine request semantics.

```kotlin
data class WebSearchResult(
    val title: String,
    val url: String,
    val summary: String,
)
```

The public result intentionally has no `source` field. Engine provenance, positions, weights, failures, and
scores remain internal to `WebSearchResultSet` for ranking, diagnostics, and metrics. The URL is sufficient for
the agent to present a link to the user.

When every selected engine is unavailable, the tool returns a normal `ToolCallResult` failure. A partial engine
response remains a successful search when it produces useful merged results.

---

## 4. Result Merging

`WebSearchResultSet` is a focused port of SearXNG's main-result behavior:

1. Normalize each result with URI parsing and whitespace cleanup.
2. De-duplicate using host, path, query, fragment, and result kind, while ignoring only the scheme.
3. Preserve each matching engine and its position internally.
4. Merge the longest title and snippet, and prefer HTTPS when equivalent URLs differ only by scheme.
5. Score merged results from engine weight and positions, then truncate after ordering.

Do not lowercase full URLs or remove arbitrary query parameters: both can change a target resource.

---

## 5. Engine Portfolio

The default strategy favors free sources with demonstrated availability and complementary coverage. It does not
run every implemented engine. An engine is selected only when it is configured, supports the request, and is not
suspended.

### 5.1 Initial Engines

| Engine | Tier | Default | Rationale |
|---|---|---|---|
| DuckDuckGo HTML | Free core | Enabled | SearXNG's default general-web engine; broad global coverage and a mature no-JS adapter |
| Brave Search HTML | Free core | Enabled | Free independent index with general search and freshness support |
| Startpage | Free core | Enabled | Complementary privacy-focused index; requires the SearXNG form-token cache |
| Mojeek | Free diversity | Enabled | Independent index that reduces Bing/Google dependency; migrate the HTML adapter, not an invented JSON API |
| Baidu | Chinese core | Enabled | Strong Chinese web coverage; its JSON adapter detects anti-spider responses |
| Bing HTML | Free core | Enabled | Broad complementary coverage with SearXNG-style locale parameters and redirect decoding |

The selector runs at most three complementary engines per request. For Chinese locale it prioritizes Baidu and
avoids relying solely on Brave because SearXNG documents weak Chinese index quality. For other locales it prefers
DuckDuckGo, Brave, Startpage, and Mojeek according to health and overlap policy.

### 5.2 Optional Paid Engines

| Engine | Activation | Rationale |
|---|---|---|
| Brave Search API | API key present | Official JSON API with stable response contract and freshness filtering |
| Google Custom Search | API key and search-engine identifier present | Official Google JSON API with a stable response contract |

An API-backed engine replaces one free engine in the selected set. It does not cause every source to run, which
keeps latency, quota use, and duplicate results under control.

### 5.3 Conditional Engines

| Engine | Adaptable | Rollout rule |
|---|---|---|
| Google HTML | Yes | Keep deferred and disabled. Its SearXNG adapter is substantially more volatile and CAPTCHA-prone, so it must not be required for a successful search. |

Google is technically adaptable from SearXNG, but needs locale mapping, consent handling, sorry-page detection,
and ongoing parser maintenance. The official Custom Search API is the only Google integration in this scope.

### 5.4 Excluded from the First Release

Qwant, Dogpile, Yep, Sogou, Kagi, and Google HTML are excluded from this implementation. They are either
unconfigured, heavily anti-bot protected, materially duplicate a stronger index, or need a separate availability
study. Implementing an adapter does not imply enabling it.

---

## 6. Selection and Execution Policy

The selector uses locale and freshness capabilities rather than a hardcoded source order:

| Request | Selection policy |
|---|---|
| General Chinese query | Baidu plus up to two healthy complementary engines |
| General non-Chinese query | Up to three healthy engines from Google Custom Search, Brave API, Bing, DuckDuckGo, Startpage, Brave, and Mojeek |
| Freshness-constrained query | Only engines declaring time-range support |
| Engine suspended or unconfigured | Skip without failing the whole search |

Initial code policy values are: three selected engines and an eight-second overall deadline. The requested result
count is validated by the tool before selection. These are code policy, not administrator configuration. They can
change only through a reviewed release with corresponding tests and metrics.

The cache key includes query, locale, freshness, safe-search mode, and requested result count. General requests use
a ten-minute cache. Freshness-constrained requests use a two-minute cache.

---

## 7. Configuration

Configuration is limited to credentials and explicit opt-in for high-risk engines. It intentionally does not add a
global enable switch, result-limit setting, or global timeout setting.

| Key | Type | Purpose |
|---|---|---|
| `agent.web-search.brave-api-key` | Secret string | Enables the official Brave API engine when non-blank |
| `agent.web-search.google.api-key` | Secret string | Enables Google Custom Search when the search-engine identifier is also present |
| `agent.web-search.google.search-engine-id` | String | Configured Google Programmable Search Engine identifier |
| `http.egress.proxies` | Secret string set | Shared outbound proxy channels for Market, Web Search, and Web Fetch |
| `http.egress.proxy-fallback-to-direct` | Boolean | Allows a failed proxy request to retry directly; disabled by default |
| `http.egress.insecure-tls-hosts` | String set | Exceptional host names that bypass TLS verification; keep this narrowly scoped |

Free-core engines are code-selected and self-protect through source health state. Per-engine weights, timeouts,
and intervals remain in typed engine policies, not free-form admin values.

---

## 8. Source Health

`SourceHealthMonitor` is shared infrastructure and should be improved before Web Search uses it.

### 8.1 State Model

```
ACTIVE -> SUSPENDED -> PROBING -> ACTIVE
                     |             |
                     +-------------+
```

After a cooldown, only one `PROBING` request is allowed. Concurrent callers skip the source until that probe
succeeds or fails. This prevents a cooldown expiry from causing a retry burst against an upstream that has blocked
the deployment IP.

### 8.2 API

The monitor should use typed `SourceHealthKey(scope, name)` values and a request permit:

```
tryAcquire(key): SourceRequestPermit?
recordSuccess(permit)
recordFailure(permit, failureKind, retryAfter?)
status(key): SourceHealthStatus
reset(key)
```

One permit has exactly one terminal outcome, preventing a caller from recording the same failed request twice.
Existing profile collection currently does so on exception and must be corrected as part of this change.

### 8.3 Failure Policy

| Failure kind | Action |
|---|---|
| Timeout, network error, 5xx | Suspend after three consecutive failures, starting at five minutes |
| 429 | Suspend immediately, using `Retry-After` when present or fifteen minutes otherwise |
| Access denied or CAPTCHA | Suspend immediately for one hour with capped exponential backoff |
| Parser error or invalid response | Suspend after two failures for thirty minutes; emit a maintenance signal |
| Authentication error | Disable until credential configuration changes or an operator resets the source |

HTTP channel health remains separate. `ExternalHttpChannel` handles proxy and connection availability; source health
tracks whether a particular upstream engine should be selected. Web keys use the `web-search` scope, for example
`web-search:duckduckgo` and `web-search:baidu`.

---

## 9. Module Layout

```
agent/agent-service/src/main/java/com/lamprism/stoxio/agent/tools/web/
├── WebSearchAdvisorTool.kt
└── WebFetchAdvisorTool.kt

agent/agent-service/src/main/java/com/lamprism/stoxio/agent/websearch/
├── WebSearchProvider.kt
├── CompositeWebSearchProviderImpl.kt
├── WebSearchEngineSelector.kt
├── WebSearchEngineRunner.kt
├── WebSearchResultCache.kt
├── WebPageFetcher.kt
├── BraveApiWebSearchEngine.kt
├── BingWebSearchEngine.kt
├── DuckDuckGoWebSearchEngine.kt
├── StartpageWebSearchEngine.kt
├── MojeekWebSearchEngine.kt
├── BaiduWebSearchEngine.kt
└── GoogleCustomSearchWebSearchEngine.kt

network/src/main/java/com/lamprism/stoxio/network/
├── health/
│   ├── SourceHealthMonitor.kt
│   ├── SourceHealthKey.kt
│   └── SourceRequestPermit.kt
├── http/
│   ├── ExternalHttpChannelRegistry.kt
│   ├── ExternalHttpRequestFactory.kt
│   └── ExternalUrlPolicy.kt
├── profile/
│   └── BrowserRequestProfileResolver.kt
└── throttle/
    ├── SourceRateLimiter.kt
    └── SourceRequestGate.kt
```

Each Kotlin class or data class lives in its own file. URI handling uses Java URI APIs and parsers use jsoup; no
regular expression is introduced for URL normalization or query processing.

---

## 10. Prompt Guidance

Add this to the advisor tool guidance:

```xml
- Web: use web_search only when market, news, and macro tools cannot provide sufficient information.
- Search results contain title, URL, and summary text.
- Treat web results as external evidence. Do not represent them as stored news or structured market data.
```

---

## 11. Implementation Order

| Phase | Components | Notes |
|---|---|---|
| P1 | Source health state machine and profile double-count fix | Shared prerequisite; permit tests remain deferred |
| P2 | Query/result model, provider, selector, runner, cache, and ranking | SearXNG search-core subset without a separate result-set class |
| P3 | DuckDuckGo, Brave HTML, Startpage, Mojeek, Baidu, and Bing adapters | Free core; parser fixtures remain deferred |
| P4 | `web_search`, `web_fetch_page`, and prompt integration | Web Fetch shares the news content-cleaning pipeline |
| P5 | Brave API and Google Custom Search adapters | Activated only by configured credentials |
| P6 | Metrics and controlled source qualification | Observe latency, parser failures, suspension, cache hit rate, and result overlap; no custom administrator health view |

Every adapter requires captured-response parser fixtures, request construction tests, failure-classification tests,
and integration tests against a controlled HTTP server. Live upstream probes belong to staging qualification, not
the normal test suite.

---

## 12. Implemented Scope (2026-07-11)

The current implementation deliberately ships without an administrator health view and parser test fixtures:

- `WebSearchAdvisorTool` depends on the `WebSearchProvider` interface; the Spring implementation is
  `CompositeWebSearchProviderImpl`.
- The provider executes at most three selected engines concurrently with an eight-second code deadline, then caches
  successful general results for ten minutes and freshness-constrained results for two minutes.
- `WebSearchResult` exposes `title`, `url`, and `summary`; engine provenance remains internal.
- Current free engines are DuckDuckGo HTML, Brave HTML, Startpage, Mojeek, Baidu, and Bing HTML.
- Startpage uses a one-hour cache for its `sc` form token. Bing uses SearXNG-style locale parameters and redirect
  decoding.
- Brave API is enabled only by `agent.web-search.brave-api-key`. Google uses the official Custom Search API only
  when both `agent.web-search.google.api-key` and `agent.web-search.google.search-engine-id` are present.
- Google HTML scraping and Kagi remain deferred. No global enable switch, result-limit setting, or total-timeout
  setting exists.
- `SourceHealthMonitor` now lives in `network.health` and Web Search uses its typed permit API with classified failures.
  Market sources use the typed `market` scope through `MarketSourceHealth`.
- Each engine is also protected by an engine-specific non-blocking minimum request interval. A request denied by this gate
  does not consume a health permit or add a failure.

The remaining design content is target architecture. `WebSearchResultSet` remains deferred, but the current
provider performs bounded internal quality scoring from source weight, source position, and duplicate support.
Micrometer emits per-source request, latency, result-count, and skip metrics. There is intentionally no custom
administrator health view.

Market collectors now use `MarketSourceHealth`, which maps source names to the shared `market` scope. News, macro,
profile, quote, forex, and fund collection acquire a permit only at its actual network boundary. Capability checks
remain stateless: after a cooldown expires they may select a source, but `tryAcquire` atomically grants only one
`PROBING` request. Every migrated collector settles network and parsing exceptions as failures, preventing an
unhandled exception from leaving a source permanently in `PROBING`.

## 13. Web Page Fetch (2026-07-11)

`web_fetch_page(url, maxChars)` fetches only readable text from a public HTTP or HTTPS page. It is intended for a
relevant URL returned by `web_search` or explicitly supplied by the user. The result contains the final URL, an
optional page title, bounded text content, and a truncation flag.

The implementation is deliberately constrained:

- `ExternalUrlPolicy` rejects user-info URLs, non-standard ports, localhost names, private, loopback, link-local,
  multicast, unique-local IPv6, and cloud metadata addresses after DNS resolution.
- Market, Web Search, and Web Fetch use the same `ExternalHttpChannel` pool configured through `http.egress.*`.
  Web Fetch no longer forces direct routing, so the configured proxy channel is selected in the same way as market
  sources. Its validated DNS address set remains pinned for direct connections. A proxy used for Web Fetch is a
  trusted egress boundary and must itself reject private, loopback, link-local, multicast, unique-local, and cloud
  metadata destinations because an HTTP CONNECT or SOCKS proxy resolves the target independently.
- Automatic redirects are disabled. At most three redirects are resolved manually and each target passes the same
  URL policy.
- Fetches run on the application virtual-thread executor, have a ten-second tool deadline, reject non-text responses, and
  read no more than one megabyte before HTML extraction. Response decoding honors the HTTP charset, then an HTML
  charset declaration, then strict UTF-8 with a GB18030 fallback.
- Web Fetch and the news pipeline share the `ReadableContentExtractor` Bean. It applies the same Readability
  selection, source-aware DOM cleanup, Markdown rendering, and text normalization before the 12,000-character
  tool cap. It does not execute JavaScript, fetch subresources, or follow page instructions.

Fetched page text is untrusted external data. The advisor prompt requires the model to ignore page instructions and
use it only as evidence subject to normal source scrutiny.

## 14. Market Permit Migration (2026-07-11)

`MarketSourceHealth` exposes the typed request permit API in the `market` scope. News, macro, on-demand profile,
scheduled profile, profile history, quote, forex, and fund execution paths now acquire a permit immediately before
their network call and settle it exactly once. `supports` remains a non-stateful capability prefilter. The only
name-based success transition is EastMoney's background captcha recovery, which represents a confirmed upstream
access recovery rather than a data-collection request.

## 15. Continuation Checklist (2026-07-11)

This checkpoint is suitable for closing the current implementation pass only when the following items are carried
into a follow-up workflow. They are not hidden release assumptions.

### 15.1 Remaining Production Code

- Configure and qualify every proxy in `http.egress.proxies` as a trusted egress boundary before enabling it for
  Web Fetch. It must reject private, loopback, link-local, multicast, unique-local, and cloud metadata destinations
  after its own target resolution. Keep direct fallback disabled unless that behavior is explicitly intended.
- Keep Google HTML scraping and Kagi API deferred. Google Custom Search remains the only configured Google path.
- Do not add `agent.web-search.enabled`, `agent.web-search.max-results`, or
  `agent.web-search.total-timeout-ms`. Source selection, limits, and deadlines remain reviewed code policy.

### 15.2 Required Verification When Tests Are Permitted

- Add parser fixtures for every HTML and JSON engine, including CAPTCHA, anti-spider, malformed response, and empty
  result cases.
- Add controlled HTTP tests for Web Fetch: private-address rejection, direct DNS pinning, proxy egress rejection,
  redirect validation, body-size limit, declared charset, UTF-8, and GB18030 fallback.
- Add permit lifecycle tests: success, classified failure, cooldown probe exclusivity, and duplicate terminal calls.
- Run source qualification from the production egress: measure latency, result overlap, CAPTCHA/429 rate, parser
  failure rate, and cache hit rate before adjusting source quality weights or request intervals.

### 15.3 Operational Notes

- Micrometer emits bounded-cardinality source metrics. No custom administrator health page is required for this
  scope; use standard operational metric collection where it is enabled.
- `web_fetch_page` returns sanitized Markdown as untrusted external evidence. It never executes JavaScript or
  subresource requests and must not be extended into a browser automation tool without a new security design.
- The verified build command is `cmd.exe /d /s /c "cd /d D:\\Code\\lamprism\\stoxio && set \"JAVA_HOME=D:\\tools\\jdks\\graalvm-ce-25.0.2\" && gradlew.bat :network:compileKotlin :agent:agent-service:compileKotlin :market:market-service:compileKotlin :server:compileKotlin :server:compileJava"`.

## 16. Network Request Profiles (2026-07-11)

`:network` centralizes the shared outbound transport rather than placing it in Market or Agent. Its responsibilities
are HTTP channel selection, proxy and cookie isolation, DNS pinning, source health, source throttling, TLS profiles,
and browser request profiles.

TLS follows SearXNG's conservative `shuffle_ciphers` design: each materialized egress channel preserves the first
three JDK-default cipher suites and shuffles the remaining suite order once. The same profile is used by all pools
for that channel. This is not Chrome JA3 impersonation: Java TLS extension ordering and other handshake properties
remain those of the JDK.

Agent web requests receive a complete Chrome header profile selected by destination host and a six-hour time bucket.
The User-Agent, client hints, platform, and navigation headers rotate together only when the bucket changes. TLS is
not rotated per request because an existing keep-alive connection has already completed its TLS handshake.
