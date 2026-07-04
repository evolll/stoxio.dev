# SearXNG Architecture Investigation Report

**Date**: 2026-07-03
**Source**: https://github.com/searxng/searxng (master, commit 6797378)
**Purpose**: Provide precise guidance for Java rewrite of web search aggregation

---

## 1. Project Overview

| Property      | Value                                              |
|---------------|----------------------------------------------------|
| Language      | Python 81.7%, Shell 6.1%, HTML 5.1%                |
| Web framework | Flask                                              |
| HTTP client   | httpx (async, runs on dedicated event-loop thread) |
| HTML parser   | lxml (XPath-based)                                 |
| License       | AGPL-3.0                                           |
| Total engines | 247 `.py` files in `searx/engines/`                |

### Core files (absolute paths)

| Component           | Path                                             |
|---------------------|--------------------------------------------------|
| App init            | `/tmp/searxng/searx/__init__.py`                 |
| Flask routes        | `/tmp/searxng/searx/webapp.py`                   |
| Search pipeline     | `/tmp/searxng/searx/search/__init__.py`          |
| Result container    | `/tmp/searxng/searx/results.py`                  |
| Network layer       | `/tmp/searxng/searx/network/network.py`          |
| HTTP client factory | `/tmp/searxng/searx/network/client.py`           |
| Engine loader       | `/tmp/searxng/searx/engines/__init__.py`         |
| Engine base classes | `/tmp/searxng/searx/enginelib/__init__.py`       |
| Online processor    | `/tmp/searxng/searx/search/processors/online.py` |
| Cache               | `/tmp/searxng/searx/cache.py`                    |
| Settings            | `/tmp/searxng/searx/settings.yml`                |
| Settings loader     | `/tmp/searxng/searx/settings_loader.py`          |
| Result types        | `/tmp/searxng/searx/result_types/`               |
| Plugin system       | `/tmp/searxng/searx/plugins/_core.py`            |

---

## 2. Architecture: What We Need vs What We Can Skip

### Must port (core search pipeline)

| Component                 | Why needed                                              | Java analogue                                   |
|---------------------------|---------------------------------------------------------|-------------------------------------------------|
| Engine module pattern     | Each engine = `request()` + `response()`                | `WebSearchClient` interface                     |
| OnlineProcessor flow      | Call engine.request() -> HTTP -> call engine.response() | `WebSearchSourceChain.search()`                 |
| Fallback chain            | Try engines in priority order                           | `WebSearchSourceChain`                          |
| Result dedup (hash-based) | Same URL from different engines                         | `HashSet<String>` of URLs                       |
| HTTP client config        | Chrome UA, browser headers, rate limiting               | Apache HttpClient 5 + `MarketHttpConfiguration` |

### Can skip (SearXNG-specific, not needed for our simple aggregation)

| Component                             | Why skip                                  |
|---------------------------------------|-------------------------------------------|
| Flask webapp + Jinja2 templates       | We only need the search API, not a web UI |
| User preferences / cookies            | Our Agent has no per-user search prefs    |
| Plugin system (13 plugins)            | Not needed for search aggregation         |
| Answerer system (random, stats)       | Not needed                                |
| Bot detection / limiter               | Not running public instance               |
| Engine traits (locale/region mapping) | Our engines don't need locale negotiation |
| Infobox merging                       | Only web results needed                   |
| Image/video/news engine types         | Only web search needed                    |
| External bang handling (`!g`, `!w`)   | Not needed                                |
| TLS fingerprint randomization         | Overkill for our use case                 |
| SOCKS proxy / Tor support             | Not needed                                |
| Metrics (Prometheus)                  | Not needed                                |

---

## 3. Core Search Pipeline (Flow Diagram)

```
WebSearchSourceChain.search(query, n)
  │
  ├─ for each client in [Mojeek, DDG, Bing, Google]:
  │     │
  │     ├─ client.search(query, n)
  │     │     │
  │     │     ├─ Build URL/POST params (engine-specific)
  │     │     ├─ HTTP GET/POST via Apache HttpClient 5
  │     │     ├─ Parse response (JSON or HTML)
  │     │     └─ Return List<WebSearchResult>
  │     │
  │     ├─ if results non-empty → return (fallback stops)
  │     └─ if failed → log error, try next
  │
  └─ if all failed → return error
```

This is **much simpler** than SearXNG's full pipeline which:

1. Spawns ALL selected engines in parallel threads
2. Merges results from all engines with weighted scoring
3. Sorts by score with category-aware interleaving

We do **fallback, not parallel merge** — so we skip the entire ResultContainer/score/group complexity.

---

## 4. Engine Implementation Details

### 4.1 Mojeek (JSON API)

**Not in SearXNG** — this is our own addition. Easiest to implement.

```
GET https://api.mojeek.com/search?q={query}&fmt=json&api_key={key}

Response:
{
  "type": "web",
  "response": {
    "results": [
      {
        "title": "...",
        "url": "https://...",
        "desc": "...",
        "date": "2026-07-03"
      }
    ]
  }
}
```

**Effort**: ~30 lines, no HTML parsing.

---

### 4.2 DuckDuckGo Lite

**File**: `/tmp/searxng/searx/engines/duckduckgo.py` (618 lines, but we only need ~100)

**Key mechanics** (from source header comments, lines 1-166):

- Uses `POST https://html.duckduckgo.com/html/` with form data
- **No API key needed**
- `request()` at line 362: builds POST form data with query, region (`kl`), time range (`df`), cookies
- `response()` at line 466: parses HTML with XPath `//div[@id="links"]/div[contains(@class, "web-result")]`
- **VQD token system** (lines 230-251): For pagination, DDG requires a `vqd` token. The first page response contains a
  `<input name="vqd">` in the form. This must be cached and sent for subsequent pages.
    - Cache key: `secret_hash(query + "//" + User-Agent)`
    - TTL: 1 hour
    - If we only need first page (n <= 10), we don't need VQD at all.

**Critical headers** (lines 382-389):

```
User-Agent: (static, generated once)
Sec-Fetch-Dest: document
Sec-Fetch-Mode: navigate
Sec-Fetch-Site: same-origin
Sec-Fetch-User: ?1
Referer: https://html.duckduckgo.com/
Accept-Language: {locale},{locale}-{LOCALE};q=0.7
```

**CAPTCHA detection** (line 459-463):

```python
def is_ddg_captcha(dom):
    return bool(eval_xpath(dom, "//form[@id='challenge-form']"))
```

**HTML parsing** (lines 494-503): DDG lite returns a simple HTML table. Each result is a `<div>` with class `web-result`
inside `//div[@id="links"]`:

```html
<div id="links">
  <div class="web-result">
    <h2><a href="...">Title</a></h2>
    <a class="result__snippet">Snippet text</a>
  </div>
</div>
```

**Implementation for Java**:

```java
// POST to https://html.duckduckgo.com/html/
// Body: q={query}&kl=wt-wt (form-urlencoded)
// Headers: Sec-Fetch-Mode=navigate, Referer=https://html.duckduckgo.com/
// User-Agent: Chrome 148 (from MarketHttpConfiguration)
// 
// Parse with jsoup:
// doc.select("#links .web-result").forEach(result -> {
//   title = result.select("h2 a").text()
//   url   = result.select("h2 a").attr("href")
//   snippet = result.select("a.result__snippet").text()
// })
//
// CAPTCHA detection:
// if (doc.select("#challenge-form").size() > 0) -> CAPTCHA, fallback
```

---

### 4.3 Bing

**File**: `/tmp/searxng/searx/engines/bing.py` (210 lines)

**Key mechanics**:

- Uses `GET https://www.bing.com/search?q={query}&adlt={safesearch}&mkt={locale}`
- **No API key needed**
- `request()` at line 96: Builds URL with query params
- `response()` at line 115: Parses HTML with XPath

**Critical details**:

- **Bing link wrapping** (lines 133-143): Bing wraps result URLs in `https://www.bing.com/ck/a?u=<base64url>`. The code
  decodes this:
  ```python
  if href.startswith("https://www.bing.com/ck/a?"):
      qs = parse_qs(urlparse(href).query)
      u_val = qs.get("u")[0]
      if u_val.startswith("a1"):
          encoded = u_val[2:]
          href = base64.urlsafe_b64decode(encoded + "==").decode("utf-8")
  ```
  **This is crucial** — without decoding, we get Bing redirect URLs.

- **Header override** (line 93): Bing needs explicit `Accept-Language`:
  ```python
  params["headers"]["Accept-Language"] = f"{engine_region},{lang};q=0.9"
  ```

**HTML parsing** (lines 122-153):

```html
<ol id="b_results">
  <li class="b_algo">
    <h2><a href="https://...">Title</a></h2>
    <p><span class="algoSlug_icon">decorative icon</span>Snippet content</p>
  </li>
</ol>
```

**Implementation for Java**:

```java
// GET https://www.bing.com/search?q={query}&adlt=off&mkt=en-US
// Decorate with: User-Agent (Chrome), Accept-Language
//
// Parse with jsoup:
// doc.select("#b_results .b_algo").forEach(item -> {
//   link = item.select("h2 a").first()
//   href = link.attr("href")
//   if (href.startsWith("https://www.bing.com/ck/a?")) {
//     // decode base64url "u" parameter
//     String u = ... // parse query string, get "u" param
//     if (u.startsWith("a1")) {
//       href = new String(Base64.getUrlDecoder().decode(u.substring(2) + padding))
//     }
//   }
//   title = link.text()
//   snippet = item.select("p").text()  // strip .algoSlug_icon spans
// })
//
// Rate limiting: max 1 req / 2-3 seconds, or Bing returns CAPTCHA
```

---

### 4.4 Google

**File**: `/tmp/searxng/searx/engines/google.py` (537 lines)

**Key mechanics**:

- Uses `GET https://www.google.{tld}/search?q={query}&hl={lang}&lr={lang}&cr={country}&start={offset}&filter=0`
- **No API key needed**
- **Aggressive anti-bot**: Google uses CAPTCHA/sorry pages extensively

**Anti-bot detection** (lines 282-303):

```python
def detect_google_sorry(resp):
    # 1. Redirect to sorry.google.com
    if resp.url.host == "sorry.google.com" or resp.url.path.startswith("/sorry"):
        raise SearxEngineCaptchaException()
    # 2. HTTP 302 redirect to sorry page
    if resp.status_code == 302:
        raise SearxEngineCaptchaException()
    # 3. Short response (<2000 bytes) containing "/sorry/"
    if len(resp.text) < 2000 and "/sorry/" in resp.text:
        raise SearxEngineCaptchaException()
```

**Headers** (lines 270-278):

```python
headers["Accept"] = "*/*"
headers["User-Agent"] = gen_gsa_useragent()  # Google-specific UA
cookies["CONSENT"] = "YES+"  # GDPR consent bypass
```

**URL structure** (lines 312-346):

```python
query_url = (
    "https://" + google_info["subdomain"] + "/search?" + urlencode({
        "q": query,
        "hl": lang_code + "-" + country,     # interface language
        "lr": "lang_" + lang_code,            # language restrict
        "cr": "country" + country,            # country restrict
        "filter": "0",
        "start": (page - 1) * 10,
        "ie": "utf8",
        "oe": "utf8",
    })
)
if time_range:
    query_url += "&tbs=qdr:" + time_range_dict[time_range]
if safesearch:
    query_url += "&safe=" + filter_mapping[safesearch]
```

**HTML parsing** (lines 374-421): Google's HTML is the most complex and changes frequently.

```python
for result in eval_xpath_list(dom, '//a[@data-ved and not(@class)]'):
    title_tag = eval_xpath_getindex(result, './/div[@style]', 0)
    title = extract_text(title_tag)
    raw_url = result.get("href")
    if raw_url.startswith('/url?q='):
        url = unquote(raw_url[7:].split("&sa=U")[0])  # strip redirect wrapper
    content_nodes = eval_xpath(result, '../..//div[contains(@class, "ilUpNd H66NU aSRlid")]')
```

**Google is the hardest**:

- HTML structure changes frequently (SearXNG's parser has been updated many times)
- Anti-bot is aggressive (CAPTCHA after a few requests from same IP)
- Requires random `arc_id` token (line 80-98) regenerated every hour

**Implementation for Java**:

```java
// GET https://www.google.com/search?q={query}&hl=en&lr=lang_en&filter=0&start=0
// Headers: User-Agent (Chrome + GSA identifier), Accept=*/*
// Cookies: CONSENT=YES+
//
// ANTI-BOT CHECK:
// if (response URL contains "sorry" || status == 302 || body.length < 2000 && body contains "/sorry/")
//   -> CAPTCHA, skip to fallback
//
// Parse with jsoup:
// doc.select("a[data-ved]:not([class])").forEach(result -> {
//   // Google's HTML structure is brittle
//   // Current selectors (may break at any time):
//   titleEl = result.select("div[style]").first()
//   href = result.attr("href")
//   if (href.startsWith("/url?q=")) {
//     href = URLDecoder.decode(href.substring(6).split("&sa=U")[0])
//   }
//   contentEl = result.parent().parent().select("div[class*=ilUpNd]").first()
// })
//
// WARNING: Expect frequent parser maintenance
```

---

## 5. HTTP Layer Comparison

| Feature            | SearXNG (Python)                        | Our Java                                    |
|--------------------|-----------------------------------------|---------------------------------------------|
| HTTP client        | httpx (async)                           | Apache HttpClient 5                         |
| Connection pool    | Per-network (per-engine)                | Global (from `MarketHttpConfiguration`)     |
| User-Agent         | `gen_useragent()` (randomized Chrome)   | Chrome 148 fingerprint (already configured) |
| Browser headers    | `sec-ch-ua`, `Sec-Fetch-*`, `DNT`, etc. | Already configured                          |
| Proxy support      | HTTP, HTTPS, SOCKS4/5                   | Not needed                                  |
| TLS fingerprinting | Cipher shuffle (random)                 | Not needed                                  |
| Retry              | Per-network config                      | Handle in fallback chain                    |
| Timeout            | Per-engine (configured in settings)     | Per-client in fallback chain                |

**Key insight**: Our existing `MarketHttpConfiguration` (Apache HttpClient 5, Chrome 148 UA, full browser fingerprint
headers) is **already superior** to SearXNG's default setup. We don't need to port their HTTP layer.

---

## 6. Rate Limiting Strategy

SearXNG has a `limiter.py` and `botdetection/` module for public instance protection. We don't need that.

**What we do need** — per-source rate limiting to avoid IP bans:

| Source   | Risk           | Recommended limit                             |
|----------|----------------|-----------------------------------------------|
| Mojeek   | Low (JSON API) | None needed                                   |
| DDG Lite | Medium         | 1 req / 2s                                    |
| Bing     | Medium-High    | 1 req / 3s                                    |
| Google   | High           | 1 req / 5s (expect CAPTCHA after ~20 req/day) |

Implementation: simple `RateLimiter` per client using a `Duration` delay between requests (or Guava's RateLimiter).

---

## 7. Caching Strategy

SearXNG uses `ExpireCacheSQLite` for engine-internal state (DDG's VQD tokens). It does **not** cache HTTP responses.

**Our recommendation**: Add a **response cache** (Caffeine, already a project dependency):

- Cache key: `normalize(query) + "_" + n`
- TTL: 30 minutes
- Why: Avoid hitting API quotas and reduce latency for repeated queries
- NOT persisted to DB (cache is ephemeral, which is fine for search results)

---

## 8. Java Implementation Architecture

```
┌─────────────────────────────────────────────────────┐
│                  WebSearchAdvisorTool                │
│  (@Component implements HeadlessAdvisorTool)         │
│  @Tool(name = "web_search")                          │
│  @Tool(name = "web_fetch_page")                      │
└────────────────────┬────────────────────────────────┘
                     │
┌────────────────────▼────────────────────────────────┐
│              WebSearchSourceChain                    │
│  (fallback chain with SourceHealthMonitor)           │
└─┬─────────┬──────────┬──────────┬──────────────────┘
  │         │          │          │
  ▼         ▼          ▼          ▼
Mojeek    DDG        Bing      Google
JSON      POST/HTML  GET/HTML  GET/HTML
API       jsoup      jsoup     jsoup
(30 lines) (80 lines) (120 lines) (150 lines)
```

### Key classes

```java
// Interface (replaces SearXNG's engine module convention)
interface WebSearchClient {
    String name();
    boolean isEnabled();            // key configured, source healthy
    List<WebSearchResult> search(String query, int n);
}

// Result model
record WebSearchResult(String title, String url, String snippet, String publishTime, String source) {}

// Fallback chain
@Component
class WebSearchSourceChain {
    private final List<WebSearchClient> clients;  // priority order
    private final Cache<String, List<WebSearchResult>> cache;
    
    List<WebSearchResult> search(String query, int n) {
        var cacheKey = query.toLowerCase().trim() + "_" + n;
        var cached = cache.getIfPresent(cacheKey);
        if (cached != null) return cached;
        
        for (var client : clients) {
            if (!client.isEnabled()) continue;
            try {
                var results = client.search(query, n);
                if (!results.isEmpty()) {
                    cache.put(cacheKey, results);
                    return results;
                }
            } catch (Exception e) {
                log.warn("{} search failed: {}", client.name(), e.getMessage());
                // mark source as unhealthy (cooldown)
            }
        }
        return List.of(); // or throw
    }
}
```

---

## 9. Anti-Bot Summary by Source

| Source | Anti-bot mechanism                      | How to handle in Java                                                               |
|--------|-----------------------------------------|-------------------------------------------------------------------------------------|
| Mojeek | None (JSON API)                         | Nothing needed                                                                      |
| DDG    | VQD token for pagination                | Skip if only page 1 (<10 results). CAPTCHA via `#challenge-form` check              |
| Bing   | Rate-based CAPTCHA                      | Limit to 1 req/3s. Detect CAPTCHA by checking for "captcha" in URL/body             |
| Google | CAPTCHA/sorry page, browser fingerprint | Detect via URL containing "sorry", 302 redirect, or body <2000 bytes with "/sorry/" |

For all HTML-scraped sources, **Chrome UA + browser fingerprint headers** (already in `MarketHttpConfiguration`) is the
baseline requirement. Without these, Google and Bing will block immediately.

---

## 10. Effort Estimate Summary

| Component                            | Files  | Lines    | Difficulty                | Time     |
|--------------------------------------|--------|----------|---------------------------|----------|
| `WebSearchClient` interface          | 1      | 10       | Trivial                   | 10min    |
| `WebSearchResult` / `WebPageContent` | 2      | 30       | Trivial                   | 15min    |
| `WebSearchConfigKeys`                | 1      | 25       | Trivial                   | 15min    |
| `MojeekSearchClient`                 | 1      | 30       | Easy                      | 30min    |
| `DuckDuckGoLiteClient`               | 1      | 80       | Easy                      | 1h       |
| `BingSearchClient`                   | 1      | 120      | Medium (URL decode trick) | 2h       |
| `GoogleSearchClient`                 | 1      | 150      | Hard (brittle HTML)       | 4h       |
| `WebSearchSourceChain`               | 1      | 60       | Easy                      | 1h       |
| `WebSearchAdvisorTool`               | 1      | 50       | Easy                      | 30min    |
| `WebSearchCache` (Caffeine)          | Inline | 20       | Trivial                   | 15min    |
| System prompt changes                | 1 file | +20      | Trivial                   | 15min    |
| **Total**                            | **11** | **~600** |                           | **~10h** |

---

## 11. Key Gotchas from SearXNG's Experience

1. **Google changes HTML structure frequently** — SearXNG's Google parser has been updated many times over 8 years.
   Expect maintenance.

2. **Bing URL wrapping** — Always decode `https://www.bing.com/ck/a?u=<base64url>` or results will be broken.

3. **DDG doesn't accept queries >499 chars** — SearXNG truncates at 499. We should too.

4. **IP reputation matters** — SearXNG runs on dedicated IPs. If our server IP gets flagged by Google, even the fallback
   chain won't help. Consider that SearXNG as a container on a clean IP may actually work better.

5. **DDG blocks non-browser User-Agents** — `curl` and raw `Java/HttpClient` UAs get blocked immediately. Our Chrome UA
   from `MarketHttpConfiguration` should work.

6. **All HTML-scraped sources can break without notice** — SearXNG handles this gracefully by catching parse errors and
   treating them as "no results" (not crashing). Our implementation should do the same — wrap parser in try-catch, log,
   fallback.
