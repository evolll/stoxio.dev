# Web Search Tool Design

**Date**: 2026-07-03
**Status**: Design complete, not yet implemented

---

## 1. Motivation

Existing structured sources (`market_*`, `news_*`, `macro_*`) cover exchange-traded data and licensed news feeds but
cannot reach:

- Breaking news before structured sources ingest them
- Long-tail financial information (small-cap companies, regional news)
- General web content (tech trends, policy docs, company announcements)
- Social media discussion, blog analysis, forum sentiment

A web search tool gives the Agent a general-purpose information retrieval fallback.

---

## 2. Design Decisions

| Decision                     | Choice                                                                | Rationale                                                                                                          |
|------------------------------|-----------------------------------------------------------------------|--------------------------------------------------------------------------------------------------------------------|
| Search coverage              | Financial + general                                                   | Agent can search anything it lacks data for                                                                        |
| SKILL framework              | **Deferred**                                                          | Only one optional capability now. Revisit when 3-5 accumulate                                                      |
| Implementation               | Java self-written aggregation                                         | No external container. jsoup (existing dep) for HTML                                                               |
| Sources (priority)           | Mojeek → Yep → Qwant → Dogpile → Swisscows → DDG Lite → Bing → Google | JSON API first, HTML scrape as last fallback                                                                       |
| Aggregation model            | Parallel primary tier + sequential fallback                           | Yep+Qwant+Dogpile parallel (2s timeout), merge results. If < 3 results, fallback to remaining sources sequentially |
| Content quality              | Minimum result threshold (>= 3)                                       | Prevents weak-index sources from blocking strong ones                                                              |
| Tool surface                 | `web_search` + `web_fetch_page`                                       | Same pattern as `news_search` + `news_get_article`                                                                 |
| Search result model          | Title + URL + snippet + publishTime + source                          | Enough for Agent to decide whether to fetch full page                                                              |
| Cache                        | Caffeine, key=normalize(query)_n, TTL=30min                           | Reduces API calls, speeds up repeated queries                                                                      |
| Health Monitor               | 3-state + exponential backoff                                         | HEALTHY → COOLDOWN(5min) → 3 failures → DISABLED(1h)                                                               |
| JSON source rate limiting    | Light (1 req/s)                                                       | Official APIs designed for programmatic access                                                                     |
| HTML source rate limiting    | Aggressive (DDG 2s, Bing 3s, Google 5s)                               | Anti-bot protection                                                                                                |
| web_fetch_page rate limiting | Per-domain 1 req/3s                                                   | Prevent target site blocking                                                                                       |
| Content extraction           | jsoup self-implemented Readability scoring                            | Lightweight, no outdated library dependency                                                                        |
| Agent usage limit            | Prompt guidance + 5 calls/conversation hard limit                     | Prevents unnecessary usage                                                                                         |
| Quota tracking               | v1 none (deferred)                                                    | Monitor Brave API quota usage in production first                                                                  |

---

## 3. Search Source Details

### 3.1 Priority order

```
Tier 1 — JSON, parallel (2s timeout)
┌─ Yep (api.yep.com)          — Bing index, no key, 30 lines
├─ Qwant (api.qwant.com/v3)    — Own index, no key, 40 lines
└─ Dogpile (dogpile.com/api)   — Metasearch (Google+Bing+Yahoo), no key, 30 lines
 │
 │ if merged results < 3
 ▼
Tier 2 — JSON, sequential
┌─ Mojeek   — JSON + API key, ~50k evaluation quota
├─ Swisscows — JSON, no key, SHA256 signature
└─ Brave API — JSON + API key, 2000 free/month
 │
 │ if still < 3 results
 ▼
Tier 3 — HTML scrape, sequential
┌─ DDG Lite — POST form, jsoup, 1 req/2s
├─ Bing     — GET, jsoup, URL decode needed, 1 req/3s
└─ Google   — GET, jsoup, fragile HTML, 1 req/5s
```

### 3.2 Source details

**Yep** (`/tmp/searxng/searx/engines/yep.py`, 140 lines)

```
GET https://api.yep.com/search?query={q}&safeSearch=off&limit={n}
Headers: Referer: https://yep.com/, Origin: https://yep.com
Response: JSON array at root[1]["results"] → url, title, snippet
Key insight: Uses Bing index. No API key. No anti-bot.
Effort: ~30 lines
```

**Qwant** (`/tmp/searxng/searx/engines/qwant.py`, 339 lines)

```
GET https://api.qwant.com/v3/search/web?q={q}&count={n}&locale=en_US&offset=0&safesearch=0
Response: JSON → data.result.items.mainline[].items[] → url, title, desc
Key insight: Clean JSON API, no auth. Rate limit via error_code=24.
Effort: ~40 lines
```

**Dogpile** (`/tmp/searxng/searx/engines/dogpile.py`)

```
POST https://www.dogpile.com/api/search
JSON body: { "query": q, "page": 1, "lang": "en" }
Response: JSON array → url, title, snippet
Key insight: Metasearch engine, aggregates Google/Bing/Yahoo results.
Effort: ~30 lines
```

For remaining JSON sources (Mojeek, Swisscows, Brave API) and HTML sources (DDG, Bing, Google), see
`anti-scraping-guide.md`.

---

## 4. Aggregation Flow

### 4.1 Parallel primary tier

```java
List<WebSearchResult> search(String query, int n) {
    String cacheKey = normalize(query) + "_" + n;
    
    // 1. Check cache
    List<WebSearchResult> cached = cache.getIfPresent(cacheKey);
    if (cached != null) return cached;
    
    // 2. Parallel primary JSON sources
    var futures = Map.of(
        yep, CompletableFuture.supplyAsync(() -> yep.search(query, n)),
        qwant, CompletableFuture.supplyAsync(() -> qwant.search(query, n)),
        dogpile, CompletableFuture.supplyAsync(() -> dogpile.search(query, n))
    );
    
    try { allOf(futures.values()).get(2, SECONDS); } catch (TimeoutException e) {}
    
    var merged = dedupByUrl(futures);
    if (merged.size() >= MIN_RESULTS) {
        cache.put(cacheKey, merged);
        return merged;
    }
    
    // 3. Sequential secondary sources
    for (var client : List.of(swisscows, braveApi)) {
        if (!client.isHealthy()) continue;
        var results = client.search(query, n);
        addWithDedup(merged, results);
        if (merged.size() >= n) break;
    }
    if (merged.size() >= MIN_RESULTS) {
        cache.put(cacheKey, merged);
        return merged;
    }
    
    // 4. HTML scrape fallback (slow)
    for (var client : List.of(ddgLite, bing, google)) {
        if (!client.isHealthy()) continue;
        rateLimiter(client).acquire();
        var results = client.search(query, n);
        if (hasCaptcha(client, results)) continue; // skip, try next
        addWithDedup(merged, results);
        if (merged.size() >= MIN_RESULTS) break;
    }
    
    cache.put(cacheKey, merged);
    return merged;
}
```

### 4.2 Result dedup

```java
// Dedup by URL (normalized: lowercase, trailing slash removed)
Map<String, WebSearchResult> deduped = new LinkedHashMap<>();
for (var r : results) {
    deduped.putIfAbsent(normalizeUrl(r.url()), r);
}
```

### 4.3 Minimum result threshold

MIN_RESULTS = 3. If a tier returns < 3 deduped results, continue to the next tier. This prevents weak-index sources (
e.g., Swisscows) from blocking strong ones (Bing, Google).

---

## 5. Caching

```java
Cache<String, List<WebSearchResult>> cache = Caffeine.newBuilder()
    .maximumSize(500)
    .expireAfterWrite(30, TimeUnit.MINUTES)
    .build();

// Cache key: normalized query + result count
// normalize() = trim, lowercase, collapse whitespace
String cacheKey = query.trim().toLowerCase().replaceAll("\\s+", " ") + "_" + n;
```

Cache is checked before any HTTP calls. Cache is written after successful search.

**What is cached**: Final merged result list (not per-source). This means the same query in the same conversation (or
across conversations within 30min) hits cache.

---

## 6. Source Health Monitor

### States

```
HEALTHY
  │ CAPTCHA / 429 / 5xx
  ▼
COOLDOWN (5 min)
  │ timer expires → retry
  │ if succeeds
  ├─→ HEALTHY
  │ if fails again (consecutive failure count >= 3)
  ▼
DISABLED (1 hour)
  │ timer expires → back to COOLDOWN for retry
  │ if succeeds
  └─→ HEALTHY
```

### Implementation

```java
class SourceHealth {
    enum State { HEALTHY, COOLDOWN, DISABLED }
    
    record Status(State state, Instant cooldownUntil, int consecutiveFailures) {}
    
    ConcurrentHashMap<String, Status> sources = new ConcurrentHashMap<>();
    
    boolean isHealthy(String source) { /* check states */ }
    
    void onSuccess(String source) { /* reset to HEALTHY */ }
    
    void onError(String source, ErrorType type) {
        switch (type) {
            case CAPTCHA, HTTP_429, HTTP_5xx -> {
                int fails = ++consecutiveFailures;
                if (fails >= 3) setState(DISABLED, 1h);
                else setState(COOLDOWN, 5min);
            }
            case TIMEOUT, PARSE_ERROR -> {} // no cooldown, just log
        }
    }
}
```

---

## 7. web_fetch_page Design

```
Agent calls web_fetch_page(url)
  │
  ├─ 1. VALIDATE URL
  │   Only http:// and https:// allowed. Reject everything else.
  │
  ├─ 2. CHECK CACHE (1h TTL, key = url)
  │   HIT → return cached
  │
  ├─ 3. RATE LIMIT
  │   Per-domain: 1 req / 3s. Prevents target site blocking.
  │
  ├─ 4. FETCH
  │   GET url with browser fingerprint headers (Chrome UA, etc.)
  │   Follow redirects (max 5).
  │   Timeout: 10s.
  │
  ├─ 5. CHECK Content-Type
  │   text/html → extract with Readability algorithm
  │   text/plain → first 10000 chars
  │   other → return "Cannot extract content from [type]"
  │
  ├─ 6. EXTRACT CONTENT (for HTML)
  │   Parse with jsoup. Self-implemented Readability scoring:
  │   1. Remove non-content tags: script, style, nav, footer, aside, form
  │   2. Remove by class/id: .sidebar, .comments, #footer, .ad-*, .nav
  │   3. Score remaining block elements:
  │      - textLengthScore: longer = higher (log scale, cap at 500)
  │      - linkDensityScore: fewer links = higher
  │      - tagBonus: article+50, p+20, div+10, section+5
  │      - commaBonus: more commas = higher (prose indicator)
  │   4. Pick highest score, walk up to content root ancestor
  │   5. Extract clean text, truncate to 10000 chars
  │   Reference: simplified Mozilla Readability algorithm
  │
  ├─ 7. WRITE CACHE & RETURN
  │   Return WebPageContent(url, title, content)
```

---

## 8. Agent Usage Limit

```kotlin
@Component
class WebSearchAdvisorTool(
    private val searchChain: WebSearchSourceChain,
    private val fetcher: WebPageFetcher,
    private val conversationService: ConversationService,
) : HeadlessAdvisorTool {
    
    // Per-conversation search count (Caffeine, 1h expiry)
    private val searchCounts: Cache<String, AtomicInteger> = Caffeine.newBuilder()
        .expireAfterWrite(1, TimeUnit.HOURS)
        .build()
    
    companion object {
        private const val MAX_SEARCHES_PER_CONVERSATION = 5
    }
    
    @Tool(name = "web_search", ...)
    fun search(
        @P(...) query: String,
        @P(...) n: Int,
    ): ToolCallResult<List<WebSearchResult>> {
        val conversationId = resolveConversationId() // from thread context or advisor service
        val count = searchCounts.get(conversationId) { AtomicInteger(0) }
        if (count.incrementAndGet() > MAX_SEARCHES_PER_CONVERSATION) {
            return ToolCallResult.fail(
                "Web search limit reached for this conversation"
            )
        }
        // ... proceed with search
    }
}
```

Prompt guidance in `<web_search>` section:

```xml
- Prefer structured tools (market_*, news_*, macro_*) over web search.
  Use web search only when they cannot provide sufficient data.
```

---

## 9. Rate Limiting

| Source         | Type     | Limit               | Reason                           |
|----------------|----------|---------------------|----------------------------------|
| Yep            | JSON     | 1 req/s             | Courtesy                         |
| Qwant          | JSON     | 1 req/s             | API has error_code=24 rate limit |
| Dogpile        | JSON     | 1 req/s             | Courtesy                         |
| Swisscows      | JSON     | 1 req/s             | Courtesy                         |
| Mojeek         | JSON+key | 1 req/s             | Quota: ~50k total                |
| Brave API      | JSON+key | 1 req/s             | Quota: 2000/month                |
| DDG Lite       | HTML     | 1 req/2s            | Anti-bot (IP sliding window)     |
| Bing           | HTML     | 1 req/3s            | Anti-bot (slider CAPTCHA)        |
| Google         | HTML     | 1 req/5s            | Anti-bot (sorry page)            |
| web_fetch_page | HTML     | 1 req/3s per domain | Target site blocking             |

---

## 10. Module Layout

```
agent/agent-service/src/main/java/com/lamprism/stoxio/agent/tools/web/
├── WebSearchAdvisorTool.kt       # @Tool("web_search"), @Tool("web_fetch_page")
├── WebSearchResult.kt             # title, url, snippet, publishTime, source
├── WebPageContent.kt              # url, title, content
├── WebSearchClient.kt             # interface
├── WebSearchSourceChain.kt        # parallel + sequential fallback, cache, health monitor
├── WebSearchHealthMonitor.kt      # source state tracking
├── WebSearchCache.kt              # Caffeine wrapper
├── MojeekSearchClient.kt          # JSON + API key
├── YepSearchClient.kt             # JSON, no key
├── QwantSearchClient.kt           # JSON, no key
├── DogpileSearchClient.kt         # JSON, no key
├── SwisscowsSearchClient.kt       # JSON, no key, SHA256
├── BraveSearchClient.kt           # JSON + API key
├── DuckDuckGoLiteClient.kt        # HTML scrape
├── BingSearchClient.kt            # HTML scrape
├── GoogleSearchClient.kt          # HTML scrape
├── RateLimitedClient.kt           # decorator for rate limiting

config/config-api/src/main/java/com/lamprism/stoxio/config/
├── WebSearchConfigKeys.kt         # mojeek.api-key, brave.api-key
```

---

## 11. System Prompt Changes

### Add to `<tools>`:

```diff
 <tools>
 ...
+- Web: web_search for information not covered by structured sources.
+  web_fetch_page to get full text of a specific page.
+  Prefer market/news/macro tools first. web_search returns title/url/snippet/publishTime.
+  Only call web_fetch_page for results whose snippet suggests relevance.
 </tools>
```

### Add `<web_search>` section:

```xml
<web_search>
- Prefer structured tools (market_*, news_*, macro_*) over web search. Use web search only when
  they cannot provide sufficient data.
- Formulate search queries concisely, keyword-driven, as you would in a search engine.
- After web_fetch_page, cite the page content with its URL.
- Respect robots.txt and copyright; do not republish large portions of fetched content.
- You have a limited number of web searches per conversation. Use them judiciously.
</web_search>
```

### Add `<analysis_process>` section (after `<intent_defaults>`):

```xml
<analysis_process>
When the user requests substantive analysis (not a quick price check), follow this structured
process. Skip irrelevant steps and state what you skipped.

1. **Identify** — Resolve the instrument with market_resolve_instrument. If ambiguous, confirm
   with the user before proceeding.

2. **Snapshot** — Fetch market_get_quote, market_get_daily_closes (default 20d), and
   market_get_gain_loss_calendar (default 20d). Note trend direction, volatility range, and
   any notable levels.

3. **Catalysts** — Fetch news via news_list_by_instrument, then news_get_article for articles
   whose headlines suggest relevance. For topics the news pipeline does not cover, use
   web_search. Connect catalysts to price movement with as-of time.

4. **Context** — Check macro_get_latest for indicators affecting the instrument's sector or
   region. If the user holds it, also check portfolio exposure via portfolio_list_holdings.

5. **Profile** — For funds: call market_get_instrument_profile with TRADE_CONSTRAINTS before
   any actionable assessment. When fees affect the answer, also fetch FEE_SCHEDULE.

6. **Synthesize** — Key data → interpretation → outlook and risks. Follow <workflow> answer
   shape. Label judgment as your read, mention data gaps.
</analysis_process>
```

---

## 12. Implementation Order

| Phase | Components                                                                                                                                                       | Effort | Notes                                 |
|-------|------------------------------------------------------------------------------------------------------------------------------------------------------------------|--------|---------------------------------------|
| P1    | WebSearchResult, WebPageContent, WebSearchClient interface, WebSearchSourceChain, WebSearchHealthMonitor, WebSearchCache, WebSearchConfigKeys, RateLimitedClient | 4h     | Core framework                        |
| P2    | YepSearchClient                                                                                                                                                  | 30min  | JSON, no key, Bing index              |
| P3    | QwantSearchClient                                                                                                                                                | 1h     | JSON, no key                          |
| P4    | DogpileSearchClient                                                                                                                                              | 30min  | JSON, no key                          |
| P5    | MojeekSearchClient + BraveSearchClient                                                                                                                           | 1h     | JSON + API key                        |
| P6    | SwisscowsSearchClient                                                                                                                                            | 1h     | JSON + SHA256                         |
| P7    | DuckDuckGoLiteClient + BingSearchClient + GoogleSearchClient                                                                                                     | 2d     | HTML scrape, anti-bot                 |
| P8    | WebSearchAdvisorTool (both @Tool methods)                                                                                                                        | 1h     | Agent integration + quota             |
| P9    | System prompt changes                                                                                                                                            | 30min  | `<web_search>` + `<analysis_process>` |
| P10   | Integration testing                                                                                                                                              | 1d     | Verify each source works end-to-end   |
