# Web Search Tool — Anti-Scraping & Bot Mitigation Guide

**Date**: 2026-07-03
**Purpose**: Detailed reference for writing scrapers that withstand search engine bot detection

## Status update (2026-07-03): HTML scraping demoted to last-resort fallback

After surveying SearXNG's 247 engines, we found multiple **JSON API sources** that are free and keyless:

| Priority               | Source               | Type           | Effort     | Anti-bot risk |
|------------------------|----------------------|----------------|------------|---------------|
| 1                      | Mojeek               | JSON + API key | ~30 lines  | None          |
| 2                      | Yep (Bing index)     | JSON, no key   | ~30 lines  | None          |
| 3                      | Qwant                | JSON, no key   | ~40 lines  | None          |
| 4                      | Dogpile (aggregator) | JSON, no key   | ~30 lines  | None          |
| 5                      | Swisscows            | JSON, no key   | ~50 lines  | None          |
| 6                      | Brave API            | JSON + API key | ~40 lines  | None          |
| -- fallback to HTML -- |                      |                |            |               |
| 7                      | DDG Lite             | HTML scrape    | ~80 lines  | Medium        |
| 8                      | Bing                 | HTML scrape    | ~120 lines | Medium-High   |
| 9                      | Google               | HTML scrape    | ~150 lines | Very High     |

**Consequence**: The HTML scrapers (DDG, Bing, Google) are now **last-resort fallbacks only**. The detailed anti-bot
guidance below is only relevant for queries that cannot be answered by any of the 6 JSON API sources. In practice, this
means most requests will never touch HTML scraping.

The anti-bot techniques documented below are still critical for when we do fall through to HTML scrapers, but they are
no longer the primary path.

---

## Table of Contents

1. [Anatomy of Bot Detection](#1-anatomy-of-bot-detection)
2. [HTTP Fingerprint (the most important layer)](#2-http-fingerprint)
3. [Per-Engine Anti-Bot Analysis](#3-per-engine-anti-bot-analysis)
4. [Rate Limiting Strategy](#4-rate-limiting-strategy)
5. [CAPTCHA Detection & Handling](#5-captcha-detection--handling)
6. [IP Reputation Management](#6-ip-reputation-management)
7. [User-Agent Rotation Strategy](#7-user-agent-rotation-strategy)
8. [Failure Modes & Fallback Decisions](#8-failure-modes--fallback-decisions)
9. [Testing Against Bot Detection](#9-testing-against-bot-detection)

---

## 1. Anatomy of Bot Detection

Search engines use layered detection. Understanding the layers determines what we must replicate.

### Layer 1: TLS Fingerprinting (JA3 / JA3S)

The TLS handshake itself reveals the client. Browsers advertise specific cipher suites, TLS extensions, and elliptic
curves in a specific order. Python's `httpx` (used by SearXNG) is detectable. Java's `HttpClient` / Apache
`HttpClient 5` is also detectable unless configured correctly.

**What browsers do vs Java defaults:**

| Feature        | Chrome 148             | Java `HttpURLConnection`             | Apache HttpClient 5 (default)        |
|----------------|------------------------|--------------------------------------|--------------------------------------|
| TLS version    | 1.3 preferred          | 1.3 (ok)                             | 1.3 (ok)                             |
| Cipher suites  | specific set + order   | JVM default (OK but distinguishable) | JVM default (OK but distinguishable) |
| ALPN           | h2, http/1.1           | depends                              | depends                              |
| TLS extensions | 13 specific extensions | JVM default (fewer)                  | JVM default (fewer)                  |

**Impact for scraping**: Low for Google/Bing (they check higher layers first), but pattern recognition can flag "Java
HTTP client" as non-browser after sustained usage.

**Mitigation**: Stick with Apache HttpClient 5 (already in use) which is closer to browser defaults than
`HttpURLConnection`. The existing `MarketHttpConfiguration` already handles this.

### Layer 2: HTTP Header Fingerprinting

This is the **most commonly checked** and the most important to get right. Each engine checks different combinations.

**Critical headers that browsers always send:**

```
Host: www.bing.com
Connection: keep-alive
sec-ch-ua: "Chromium";v="148", "Google Chrome";v="148", "Not=Brand";v="99"
sec-ch-ua-mobile: ?0
sec-ch-ua-platform: "macOS"
DNT: 1
Upgrade-Insecure-Requests: 1
User-Agent: Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 ...
Accept: text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8
Sec-Fetch-Site: none
Sec-Fetch-Mode: navigate
Sec-Fetch-User: ?1
Sec-Fetch-Dest: document
Accept-Encoding: gzip, deflate, br
Accept-Language: en-US,en;q=0.9
```

**Headers that scream "BOT" when missing or wrong:**
Missing `sec-ch-ua` → high bot signal
Wrong order of `Accept` → moderate bot signal
Missing `Sec-Fetch-*` → high bot signal (checked by DDG, Google)
Wrong `Accept-Language` format → low but cumulative signal

**Implementation:** Our existing `MarketHttpConfiguration` already sends Chrome 148 fingerprint with all these headers.
**This is our biggest advantage** over a naive scraper.

### Layer 3: Behavioral Detection

Engines track:

- Request rate (req/second from same IP)
- Request patterns (always exactly the same interval → bot)
- Scroll/dwell time emulation (not applicable to our use case)
- Query patterns (all financial queries → specialized bot, not a real user)

### Layer 4: JavaScript Challenges

Google (reCAPTCHA), Cloudflare (JS challenge), and increasingly Bing use JS-based challenges. These are **impossible to
pass** without a real browser (or Puppeteer/Playwright).

**For our scraping approach**: We cannot pass JS challenges. When we hit one, we fall back to the next source. The
fallback chain is the mitigation.

### Layer 5: IP Reputation

- Data center IPs are flagged faster than residential IPs
- AWS/GCP/Azure IP ranges are known and heavily throttled
- If a SearXNG instance on the same IP range already abused a source, that IP is burned

**Our project's deployment context**: We'll be running from the same server IP as the main app. If that's a cloud VM,
expect stricter rate limits from Google especially.

---

## 2. HTTP Fingerprint — Exact Specification

Every outgoing request to any search engine must carry these headers. This is the **minimum viable browser fingerprint
**.

```
User-Agent: Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/148.0.0.0 Safari/537.36
Accept: text/html,application/xhtml+xml,application/xml;q=0.9,image/webp,image/apng,*/*;q=0.8
Accept-Language: en-US,en;q=0.9
Accept-Encoding: gzip, deflate, br
DNT: 1
Connection: keep-alive
Upgrade-Insecure-Requests: 1
Sec-Fetch-Dest: document
Sec-Fetch-Mode: navigate
Sec-Fetch-Site: none
Sec-Fetch-User: ?1
sec-ch-ua: "Chromium";v="148", "Google Chrome";v="148", "Not=A?Brand";v="99"
sec-ch-ua-mobile: ?0
sec-ch-ua-platform: "macOS"
```

**Java implementation:**

```java
// In WebSearchClient base class / utility
class BrowserHeaders {
    private static final String CHROME_UA = 
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) " +
        "AppleWebKit/537.36 (KHTML, like Gecko) " +
        "Chrome/148.0.0.0 Safari/537.36";
    
    private static final String SEC_CH_UA = 
        "\"Chromium\";v=\"148\", \"Google Chrome\";v=\"148\", \"Not=A?Brand\";v=\"99\"";
    
    static HttpHeaders defaultHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.USER_AGENT, CHROME_UA);
        headers.set(HttpHeaders.ACCEPT, 
            "text/html,application/xhtml+xml,application/xml;q=0.9," +
            "image/webp,image/apng,*/*;q=0.8");
        headers.set(HttpHeaders.ACCEPT_LANGUAGE, "en-US,en;q=0.9");
        headers.set(HttpHeaders.DNT, "1");
        headers.set(HttpHeaders.CONNECTION, "keep-alive");
        headers.set("Upgrade-Insecure-Requests", "1");
        headers.set("Sec-Fetch-Dest", "document");
        headers.set("Sec-Fetch-Mode", "navigate");
        headers.set("Sec-Fetch-Site", "none");
        headers.set("Sec-Fetch-User", "?1");
        headers.set("sec-ch-ua", SEC_CH_UA);
        headers.set("sec-ch-ua-mobile", "?0");
        headers.set("sec-ch-ua-platform", "macOS");
        return headers;
    }
}
```

**What NOT to send** (anti-patterns that trigger detection):

- `Accept: application/json` or `*/*` alone
- Missing `Accept-Encoding`
- `Connection: close` (browsers use keep-alive)
- Sending headers in a non-standard order (not critical but cumulatively suspicious)

---

## 3. Per-Engine Anti-Bot Analysis

### 3.1 Mojeek — No anti-bot

Mojeek is a privacy-focused search engine with a **JSON API**. There is no scraping involved, no anti-bot detection, no
CAPTCHA.

| Risk factor        | Level        | Notes                                      |
|--------------------|--------------|--------------------------------------------|
| TLS fingerprinting | None         | JSON API endpoint                          |
| Header checking    | None         | API key authentication                     |
| Rate limiting      | Very lenient | 50k free requests across evaluation period |
| IP reputation      | Not used     |                                            |
| JS challenges      | None         |                                            |
| CAPTCHA            | None         |                                            |

**Implementation**: Standard REST client with API key in query param. No special handling needed.

---

### 3.2 DuckDuckGo Lite — Moderate anti-bot

DDG lite uses **form-based bot protection** without JS. The protection relies on:

| Risk factor        | Level    | Details                                                       |
|--------------------|----------|---------------------------------------------------------------|
| TLS fingerprinting | Low      | Not known to check                                            |
| Header checking    | **High** | Checks `Sec-Fetch-Mode: navigate`, `User-Agent`, `Referer`    |
| VQD token          | Medium   | Required for pagination, not needed for first page            |
| Rate limiting      | Medium   | IP-based sliding window, estimated ~1 req/2s                  |
| IP reputation      | Medium   | Blocks after aggressive scraping, auto-unblock after ~1h idle |
| JS challenges      | None     | Lite endpoint has no JS                                       |
| CAPTCHA            | Yes      | `#challenge-form` in response when triggered                  |

**Critical header requirements** (from SearXNG source, `duckduckgo.py` lines 382-389):

```python
headers["User-Agent"] = _HTTP_User_Agent   # must be static for VQD caching
headers["Sec-Fetch-Dest"] = "document"
headers["Sec-Fetch-Mode"] = "navigate"
headers["Sec-Fetch-Site"] = "same-origin"
headers["Sec-Fetch-User"] = "?1"
headers["Referer"] = "https://html.duckduckgo.com/"
```

**The `Sec-Fetch-Mode: navigate` header is critical for DDG**. Without it, DDG treats the request as an XHR (
same-origin) and may block or return empty results.

**Rate limit pattern**: DDG uses a sliding window — approximately 1 request per 2 seconds from the same IP. Exceeding
this triggers:

1. First: empty results (silent rate limit)
2. Persistent: CAPTCHA page with `#challenge-form`
3. Extended: IP blocked for ~1 hour

**VQD token system** (only matters if we implement pagination):

- VQD is a hash of `query + User-Agent + secret`
- First page response contains `<input name="vqd" value="...">` in the form
- Without VQD, subsequent page requests return immediate CAPTCHA
- Cached in SearXNG's SQLite with 1-hour TTL, keyed by `hash(query + "//" + UA)`

**CAPTCHA detection** (SearXNG `duckduckgo.py` line 459):

```java
// After fetching response:
Document doc = Jsoup.parse(responseBody);
if (!doc.select("#challenge-form").isEmpty()) {
    // CAPTCHA triggered — fallback to next source
    logger.warn("DDG CAPTCHA triggered");
    return List.of();  // empty, triggers fallback chain
}
```

**DDG query limit**: Max 499 characters. Queries longer than 499 cause DDG to return an error page.

---

### 3.3 Bing — Medium-High anti-bot

Bing's bot protection is stronger than DDG but weaker than Google.

| Risk factor         | Level     | Details                                                      |
|---------------------|-----------|--------------------------------------------------------------|
| TLS fingerprinting  | Low       | Not known to check                                           |
| Header checking     | **High**  | Checks `Accept-Language` format, `User-Agent`                |
| Rate limiting       | **High**  | Aggressive rate-based CAPTCHA. ~1 req/3-5s sustained         |
| IP reputation       | Medium    | Data center IPs penalized harder                             |
| JS challenges       | Sometimes | Slider/selection CAPTCHA for some queries                    |
| Cookie requirements | Medium    | `MUID` and `SRCHD` cookies tracked across requests           |
| URL wrapping        | Yes       | **All result URLs wrapped in `bing.com/ck/a?u=<base64url>`** |

**Critical implementation details**:

**1. Accept-Language matters** (SearXNG `bing.py` line 93):

```python
# Bing uses Accept-Language as a primary locale signal
params["headers"]["Accept-Language"] = f"{engine_region},{lang};q=0.9"
```

Without proper `Accept-Language`, Bing returns results in the wrong language and may deliver fewer results.

**2. Bing redirect URL decoding** (SearXNG `bing.py` lines 133-143):

```java
// Bing wraps all external URLs in:
// https://www.bing.com/ck/a?u=a1<base64url-encoded-target-url>

String decodeBingUrl(String href) {
    if (!href.contains("bing.com/ck/a")) return href;
    
    try {
        var query = new URI(href).getQuery();
        var params = parseQueryString(query);
        var u = params.get("u");
        if (u == null) return href;
        
        if (u.startsWith("a1")) {
            String encoded = u.substring(2);
            // Base64url without padding — add padding
            int padding = (4 - encoded.length() % 4) % 4;
            for (int i = 0; i < padding; i++) encoded += "=";
            // Replace URL-safe chars
            encoded = encoded.replace("-", "+").replace("_", "/");
            byte[] decoded = Base64.getDecoder().decode(encoded);
            return new String(decoded, StandardCharsets.UTF_8);
        }
    } catch (Exception e) {
        log.warn("Failed to decode Bing URL: {}", href);
    }
    return href;
}
```

**3. Rate limiting pattern**: Bing uses a "slider" CAPTCHA when rate limits are exceeded. Unlike Google's reCAPTCHA,
Bing's slider CAPTCHA **cannot be programmatically solved**. Detection:

```java
// Bing CAPTCHA detection
if (responseBody.contains("CAPTCHA") || 
    responseBody.contains("captcha") ||
    responseBody.contains("Challenge") ||
    responseUrl.contains("bing.com/?")) {
    // Rate limited — fallback
}
```

**4. Safe rate**: SearXNG community experience suggests:

- 1 request per 3 seconds: safe
- 1 request per second: CAPTCHA within 50-100 requests
- 5+ concurrent requests: immediate blocking

**5. Cookie persistence**: Bing tracks a session via `MUID` cookie. Using a single session (reusing cookies from the
first response) slightly improves reputation vs. sending no cookies at all.

---

### 3.4 Google — Very High anti-bot

Google has the most sophisticated bot detection of the four.

| Risk factor            | Level         | Details                                                                 |
|------------------------|---------------|-------------------------------------------------------------------------|
| TLS fingerprinting     | **High**      | Actively checked. Non-browser TLS patterns flagged                      |
| Header checking        | **Very High** | Full browser fingerprint required. `sec-ch-ua` mandatory                |
| Rate limiting          | **Very High** | Extremely aggressive. ~20-50 req/day before CAPTCHA from data center IP |
| IP reputation          | **Very High** | Data center IPs (GCP/AWS/Azure) heavily penalized                       |
| JS challenges          | **Always**    | reCAPTCHA or "sorry" page after threshold                               |
| Cookie requirements    | **Mandatory** | `CONSENT`, `NID`, `__Secure-*` cookies required                         |
| HTML structure changes | **Frequent**  | Parser maintenance is ongoing work                                      |

**Google's detection mechanisms (detailed)**:

**1. The "Sorry" page** — Google's primary anti-bot response:

```java
boolean isGoogleCaptcha(String url, int statusCode, String body, List<String> redirectHistory) {
    // Check 1: Redirect to sorry.google.com
    if (url.contains("sorry.google.com") || url.contains("/sorry/")) {
        return true;
    }
    
    // Check 2: HTTP 302 redirect (Google redirects BEFORE returning HTML)
    if (statusCode == 302) {
        return true;
    }
    
    // Check 3: Short response body with /sorry/ reference
    if (body.length() < 2000 && body.contains("/sorry/")) {
        return true;
    }
    
    return false;
}
```

**2. Browser fingerprint requirements for Google specifically**:
Google checks the `sec-ch-ua` header format carefully:

```
sec-ch-ua: "Chromium";v="148", "Google Chrome";v="148", "Not=A?Brand";v="99"
```

The `Not=A?Brand` value must be present and formatted correctly. Missing or wrong format → increased suspicion.

**3. Google's HTML structure (current, as of SearXNG source)**:

```java
// Google's current result HTML structure:
// <a data-ved="..." href="/url?q=https://...&sa=U&ved=...">
//   <div style="-webkit-line-clamp:2">
//     Title text here
//   </div>
// </a>
// <div class="ilUpNd H66NU aSRlid">Content snippet</div>

// Parsing approach (brittle — will break when Google changes layout):
Elements results = doc.select("a[data-ved]:not([class])");
for (Element result : results) {
    Element titleEl = result.selectFirst("div[style]");
    String title = titleEl != null ? titleEl.text() : "";
    
    String href = result.attr("href");
    if (href.startsWith("/url?q=")) {
        // Strip Google's redirect wrapper
        href = URLDecoder.decode(href.substring(7).split("&sa=")[0], "UTF-8");
    }
    
    Elements contentEls = result.parent().parent()
        .select("div[class*=ilUpNd]");
    String snippet = contentEls.isEmpty() ? "" : contentEls.get(0).text();
}
```

**4. Google's rate limit behavior**:

- First 10-20 requests from a data center IP: OK
- 20-50 requests: Intermittent "sorry" pages
- 50+ requests: Persistent CAPTCHA, IP effectively burned
- Residential IP: 100-200 requests before CAPTCHA
- With cookie warm-up (NID cookie from a real browser): 200-500 requests

**5. Cookie strategy**:
Google tracks sessions via `NID` (NID=...), `CONSENT` (GDPR), and `__Secure-*` cookies. Sending at least `CONSENT=YES+`
is mandatory (bypasses GDPR consent dialog).

```java
// Minimum Google cookies
headers.set("Cookie", "CONSENT=YES+");
```

---

## 4. Rate Limiting Strategy

### Global rate limits per source

For each HTTP-scraped source, we must enforce request spacing. These are the **maximum safe rates** based on SearXNG
community experience:

| Source   | Max req/second | Min interval | Max req/day (data center IP) |
|----------|----------------|--------------|------------------------------|
| Mojeek   | 10             | 100ms        | 50000 (API quota)            |
| DDG Lite | **0.5**        | **2s**       | ~5000                        |
| Bing     | **0.33**       | **3s**       | ~1000                        |
| Google   | **0.2**        | **5s**       | ~50 (before CAPTCHA)         |

### Implementation

```java
import java.time.Instant;
import java.util.concurrent.locks.ReentrantLock;

class RateLimitedClient implements WebSearchClient {
    private final ReentrantLock lock = new ReentrantLock();
    private Instant lastRequestTime = Instant.EPOCH;
    private final Duration minInterval;
    
    @Override
    public List<WebSearchResult> search(String query, int n) {
        lock.lock();
        try {
            Duration elapsed = Duration.between(lastRequestTime, Instant.now());
            if (elapsed.compareTo(minInterval) < 0) {
                Thread.sleep(minInterval.toMillis() - elapsed.toMillis());
            }
            lastRequestTime = Instant.now();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return List.of();
        } finally {
            lock.unlock();
        }
        
        return doSearch(query, n);
    }
}
```

### Quota allocation across the fallback chain

In production, the Agent may trigger multiple searches in quick succession. The rate limit acts as a natural throttle:

```
Agent calls web_search("AAPL news", 5)
  → Mojeek (no rate limit) → returns results immediately ✓
  
Agent calls web_search("latest AI chip stock", 5) 1 second later
  → Mojeek → returns results ✓
  
Agent calls web_search("deep niche topic not in Mojeek", 5)
  → Mojeek (0 results) → DDG (wait 2s) → returns results ✓
  → Bing (wait 3s) → Google (wait 5s) → ...
```

Each failed source in the chain adds latency, which is **desirable** — it naturally reduces request rate to downstream (
more fragile) sources.

---

## 5. CAPTCHA Detection & Handling

### Detection patterns by source

```java
enum CaptchaResult {
    NO_CAPTCHA,
    CAPTCHA_DETECTED,      // Fallback to next source
    RATE_LIMITED;           // Longer cooldown before retry
}

CaptchaResult detectCaptcha(String source, String url, int statusCode, 
                              String body, List<String> redirectChain) {
    switch (source) {
        case "mojeek":
            return CaptchaResult.NO_CAPTCHA;  // API, no CAPTCHA
        
        case "duckduckgo":
            if (body != null && body.contains("challenge-form")) {
                logger.warn("DDG CAPTCHA triggered");
                return CaptchaResult.CAPTCHA_DETECTED;
            }
            return CaptchaResult.NO_CAPTCHA;
        
        case "bing":
            // Bing returns CAPTCHA as a search results page with challenge
            if (body != null && (body.contains("CAPTCHA") || 
                body.contains("captcha") ||
                body.contains("_rGridEl"))) {  // Bing slider grid
                logger.warn("Bing CAPTCHA triggered");
                return CaptchaResult.CAPTCHA_DETECTED;
            }
            // Bing also returns 302 + redirect when rate limited
            if (statusCode == 302 && url.contains("bing.com")) {
                return CaptchaResult.RATE_LIMITED;
            }
            return CaptchaResult.NO_CAPTCHA;
        
        case "google":
            // Google "sorry" page detection
            if (url != null && (url.contains("sorry.google.com") || 
                url.contains("/sorry/"))) {
                logger.warn("Google CAPTCHA (sorry page)");
                return CaptchaResult.CAPTCHA_DETECTED;
            }
            if (statusCode == 302) {
                logger.warn("Google CAPTCHA (302 redirect)");
                return CaptchaResult.CAPTCHA_DETECTED;
            }
            if (body != null && body.length() < 2000 && body.contains("/sorry/")) {
                logger.warn("Google CAPTCHA (short body with /sorry/)");
                return CaptchaResult.CAPTCHA_DETECTED;
            }
            return CaptchaResult.NO_CAPTCHA;
    }
    return CaptchaResult.NO_CAPTCHA;
}
```

### Handling strategy

```
CAPTCHA detected
  → Mark source as unhealthy (cooldown)
  → Return empty results to trigger fallback chain
  → After cooldown period, try source again

Rate limited
  → Longer cooldown (50% longer than default)
  → Same fallback behavior

All sources exhausted
  → Return ToolCallResult.fail("All search sources unavailable")
```

### Source health state machine

```
[HEALTHY]
  │ search() → CAPTCHA
  ▼
[COOLDOWN]  ← 5 min default timer
  │ timer expires
  ▼
[HEALTHY]   ← try again
  │ if CAPTCHA again
  ▼
[COOLDOWN]  ← 15 min (backoff ×3)
  │ if STILL CAPTCHA
  ▼
[DISABLED]  ← manual reset or restart needed
  │ (or reset after 1 hour)
  ▼
[HEALTHY]
```

---

## 6. IP Reputation Management

We cannot do much about this in a single-server deployment, but here are the constraints:

### How IP reputation affects each source

| Source | Data center IP tolerance | Notes                                                            |
|--------|--------------------------|------------------------------------------------------------------|
| Mojeek | No issue                 | API-based, no IP checks                                          |
| DDG    | Medium                   | ~1 req/2s sustained works from any IP                            |
| Bing   | Low-Medium               | Works initially but degrades. Expect ~1000 req/day before issues |
| Google | Very Low                 | ~20-50 req/day from data center IP before CAPTCHA                |

### Mitigations within our control

1. **Mojeek always tried first** — handles ~80%+ of queries, preserving the other sources for fallback
2. **Use fallback aggressively** — if the first source returns results, don't call the others
3. **Cache aggressively** — same query within 30min doesn't touch any source
4. **After hitting CAPTCHA on any source, extend its cooldown** — don't keep hammering

### What we cannot fix without infrastructure changes

- If the server IP is on a known cloud range (AWS/GCP/Azure/阿里云), Google will always be stricter
- Production option: if Google is needed, consider routing it through a residential proxy — **but this is Phase 2
  territory**

---

## 7. User-Agent Rotation Strategy

### When to rotate

For Mojeek (JSON API): Use a fixed, non-browser UA. No rotation needed.

For DDG/Bing/Google (HTML scrape): The browser User-Agent should match the rest of the fingerprint.

### Strategy

**Single static UA** (SearXNG's approach for DDG):

```java
// DDG VQD is tied to the UA — changing UA invalidates cached VQD tokens
private static final String DDG_USER_AGENT = 
    "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) " +
    "AppleWebKit/537.36 (KHTML, like Gecko) " +
    "Chrome/148.0.0.0 Safari/537.36";
```

**Limited rotation set** (recommended for Bing/Google):

```java
private static final String[] USER_AGENTS = {
    // Chrome 148 macOS
    "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/148.0.0.0 Safari/537.36",
    // Chrome 147 macOS
    "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/147.0.0.0 Safari/537.36",
    // Chrome 148 Windows
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/148.0.0.0 Safari/537.36",
};

// Rotate per source, not per request (too fast rotation is itself a bot signal)
private int uaIndex = new Random().nextInt(USER_AGENTS.length);

String selectUA() {
    uaIndex = (uaIndex + 1) % USER_AGENTS.length;
    return USER_AGENTS[uaIndex];
}
```

### Anti-patterns for UA rotation

**DO NOT**:

- Rotate UA on every request (highly suspicious)
- Use ancient browsers (IE11, Firefox 60)
- Use `curl/x.y`, `python-requests/x.y`, `Java/x.y`
- Mismatch UA platform with `sec-ch-ua-platform` (e.g., UA says Windows but sec-ch-ua-platform says macOS)

---

## 8. Failure Modes & Fallback Decisions

### Complete decision tree

```
Agent calls web_search(query, n)
  │
  ├─ Check cache
  │   ├─ HIT → return cached results (fast path)
  │   └─ MISS → continue to fallback chain
  │
  ├─ Mojeek
  │   ├─ OK → return results (cache & done)
  │   ├─ API error → log, try next
  │   └─ empty results → log, try next
  │
  ├─ DDG Lite
  │   ├─ OK → return results (cache & done)
  │   ├─ CAPTCHA detected → mark cooldown, try next
  │   ├─ HTTP error (4xx/5xx) → log, try next
  │   ├─ parse error (HTML changed) → log, try next
  │   └─ empty results → log, try next
  │
  ├─ Bing
  │   ├─ OK → return results (cache & done)
  │   ├─ CAPTCHA detected → mark cooldown, try next
  │   ├─ HTTP error → log, try next
  │   └─ parse error → log, try next
  │
  ├─ Google
  │   ├─ OK → return results (cache & done)
  │   ├─ CAPTCHA/sorry → mark cooldown, try next
  │   ├─ HTTP error → log, try next
  │   └─ parse error → log, try next
  │
  └─ All failed → return ToolCallResult.fail(...)
```

### What errors are recoverable vs not

| Error type                 | Recoverable?              | Action                                |
|----------------------------|---------------------------|---------------------------------------|
| CAPTCHA (any source)       | No (next request same)    | Cooldown source, try next             |
| HTTP 429 (too many)        | Temporarily               | Cooldown source, try next             |
| HTTP 5xx                   | Temporarily               | Try next (source may be down)         |
| HTTP 403                   | Maybe (fingerprint stale) | Try next, log for review              |
| Parse error (HTML changed) | No                        | Try next (until parser updated)       |
| Timeout                    | Temporarily               | Try next                              |
| Empty results              | Not an error              | Try next (source just has no results) |

---

## 9. Testing Against Bot Detection

### How to verify each source works before deploying

**Step 1**: Manual curl test with browser headers:

```bash
# Test DDG
curl -s "https://html.duckduckgo.com/html/" \
  -H "User-Agent: Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/148.0.0.0 Safari/537.36" \
  -H "Accept: text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8" \
  -H "Sec-Fetch-Mode: navigate" \
  -H "Sec-Fetch-Site: same-origin" \
  -H "Referer: https://html.duckduckgo.com/" \
  -d "q=test&kl=wt-wt" | head -50

# Test Bing
curl -s "https://www.bing.com/search?q=test" \
  -H "User-Agent: Mozilla/5.0 ..." \
  -H "Accept-Language: en-US,en;q=0.9" \
  -H "Accept: text/html,..." \
  | head -50

# Test Google
curl -s "https://www.google.com/search?q=test&hl=en&lr=lang_en&filter=0" \
  -H "User-Agent: Mozilla/5.0 ..." \
  -H "Accept: */*" \
  -H "Cookie: CONSENT=YES+" \
  | head -50
```

**Step 2**: Verify in Java with `MarketHttpConfiguration`:

```java
// Write a simple test (can be a JUnit test) that calls each source
// and prints the first 3 results + any CAPTCHA indicators

@Test void testDDG() {
    var client = new DuckDuckGoLiteClient(restClient);
    var results = client.search("test query", 3);
    assertFalse(results.isEmpty());
    results.forEach(r -> {
        assertNotNull(r.title());
        assertNotNull(r.url());
        assertTrue(r.url().startsWith("http"));
    });
}
```

**Step 3**: Stress test (run in staging):

```java
// 50 sequential queries with 2s interval
// Verify no CAPTCHA on any source
// Monitor response times and error rates
```

---

## Summary: Anti-Bot Checklist for Java Implementation

- [ ] **HTTP headers**: All browser fingerprint headers sent (not just UA)
- [ ] **Sec-Fetch-Mode**: DDG specifically needs `Sec-Fetch-Mode: navigate`
- [ ] **Accept-Language**: Bing needs proper Accept-Language (not just "en")
- [ ] **Referer**: DDG needs `Referer: https://html.duckduckgo.com/`
- [ ] **CONSENT cookie**: Google needs `CONSENT=YES+`
- [ ] **Bing URL decode**: Must decode `bing.com/ck/a?u=a1<base64>` URLs
- [ ] **Rate limiting**: Per-source rate limiters (2s DDG, 3s Bing, 5s Google)
- [ ] **CAPTCHA detection**: Check each source's specific CAPTCHA indicators
- [ ] **Source health monitoring**: Cooldown on CAPTCHA, exponential backoff
- [ ] **Garbage in = garbage out**: Wrap all HTML parsers in try-catch (Google WILL change HTML)
