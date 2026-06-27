# News Acquisition Optimization

> 2026-06-26. Reduce news collection volume by ~10x while keeping agent coverage.
>
> Background: 10 sources × 8 categories × 30-min interval = ~7,680 items/day theoretical max. Major waste: cross-source duplicates (same event, different outlet) and non-financial noise.

---

## Overview: 5 optimizations + 1 pipeline restructure

| # | Optimization | Scope | Status |
|---|-------------|-------|--------|
| 1 | Schedule: 30min → 2h (SpEL) | `NewsCollectScheduler` | Designed |
| 2 | Per-category limit: 20 → 8 | `NewsAggregator` | Designed |
| 3 | Keyword blacklist | `NoiseKeywordFilter` | Designed |
| 4 | Content dedup (JW + guards) | `ContentDedupFilter` | Researched ✓ |
| 5 | Source priority tiebreaker | `ContentDedupFilter` | Designed |
| — | **Pipeline restructure**: centralized ContentNormalizeProcessor replaces duplicated body extraction in 7 clients | All collectors | Designed |

All 5 optimizations + pipeline restructure apply to **both** scheduled collection and Agent on-demand (`NewsAdvisorTool`), since both go through `NewsAggregator`.

---

## Pipeline

### Layer model

```
┌─────────────────────────────────────────────────────┐
│  COLLECTOR layer (source-specific, cheap)            │
│  Parse feed/API → MarketNews with raw content       │
└─────────────────────────────────────────────────────┘
                          │
                          ▼
┌─────────────────────────────────────────────────────┐
│  FILTER layer (shared, stateless, cheap)             │
│  mergeAndSort → NoiseKeywordFilter → ContentDedup   │
│  No side effects, no I/O, pure string ops           │
└─────────────────────────────────────────────────────┘
                          │
                          ▼
            take(limit)  ← only ~8 items survive
                          │
                          ▼
┌─────────────────────────────────────────────────────┐
│  PROCESSOR layer (shared, stateful, expensive)       │
│  ContentNormalizeProcessor: one HTTP fetch per survivor      │
│  HTML → extract → Markdown + generate summary       │
└─────────────────────────────────────────────────────┘
                          │
                          ▼
                      ingest
```

### Data lifecycle (what each field looks like at each layer)

| Layer | `title` | `content` | `summary` |
|-------|---------|-----------|-----------|
| **Collector output** | Feed/API headline | Raw inline text (HTML snippet, plain text, or empty) | Placeholder (same as content) |
| **Filter input** | Same | Same | Same |
| Filter: mergeAndSort | Untouched | Untouched | Untouched |
| Filter: NoiseKeywordFilter | **Matched** (title + content) | Matched | Untouched |
| Filter: ContentDedup | **Matched** (title only) | Untouched | Untouched |
| **Processor input** (= after take) | Untouched | Same raw text | Untouched |
| Processor: ContentNormalizeProcessor | Untouched | **HTML → extracted → Markdown** | **Generated from first line** |
| **Ingest** | Stored | Stored | Stored |

### What each collector outputs as `content`

| Collector | Raw input | `content` after collector | ContentNormalizeProcessor action |
|-----------|-----------|--------------------------|-------------------------|
| Rss | RSS XML `<description>` (HTML snippet) | Raw HTML snippet | HTML detected → extract page → Markdown |
| Gdelt | GDELT API (no inline body) | Empty string (has URL) | Content empty, URL exists → fetch → extract → Markdown |
| GoogleNews | RSS `<description>` (HTML snippet) | Raw HTML snippet | HTML detected → extract → Markdown |
| EastMoney | API JSON (full HTML body) | Raw HTML body | HTML detected → extract → Markdown |
| Sina | Feed JSON `intro` (plain text) | Raw intro text | Plain text, but URL exists → fetch real page → Markdown (fallback: intro text) |
| People | Scraped HTML page | Raw HTML | HTML detected → extract → Markdown |
| Xinhua | Scraped HTML page | Raw HTML | HTML detected → extract → Markdown |
| Yahoo | RSS `<description>` (HTML snippet) | stripHtml(description) → plain text | Already plain text, skip |
| Finnhub | API JSON (summary text) | API summary text | Already plain text, skip |
| SecEdgar | EDGAR filing (inline text) | Plain text | Already plain text, skip |

---

## Optimization 1: Schedule reduction

| Parameter | Before | After |
|-----------|--------|-------|
| Frequency | `0 */30 * * * ?` | `${market.news.collect.cron:0 0 */2 * * ?}` (SpEL) |
| Reduction | — | 4× (48→12 runs/day) |

---

## Optimization 2: Per-category limit

| Parameter | Before | After |
|-----------|--------|-------|
| Per-category limit | 20 | 8 |
| Note | Per-run cap, applies after mergeAndSort + filters | Combined with frequency: 12 runs × 8 items × avg 6 categories ≈ 576 items/day max |

**Move from per-collector to pipeline-level**: currently `limit` parameter is passed to each collector's `fetchCategoryNews(category, limit)`. After restructure, each collector still keeps its own `MAX_ITEMS` ceiling (50-100) to bound initial feed fetch. The pipeline's `take(limit)` (now 8) is the hard cap applied after merging all collector results.

---

## Optimization 3: Keyword blacklist (NoiseKeywordFilter)

Applied before body fetch, matches against `title + " " + content` (both raw from collector).

### English noise
```
entertainment, sports, celebrity, weather, horoscope, lottery,
football, basketball, tennis, earthquake, typhoon,
recipes, fashion, travel, video, gossip, rumor
```

### Chinese noise (catches Sina title-level ads that ContentNormalizeProcessor cannot fix)
```
开户, 期货开户, 股票开户, 安全快捷有保障,
热点栏目, 自选股, 数据中心, 行情中心, 资金流向, 模拟交易, 客户端,
MACD金叉, 金叉信号, 这些股, 涨势不错,
炒股, 配资, 加微信, 荐股, 牛股, 黑马
```

Config key: `market.news.filter.noise-keywords` (comma-separated, default includes both sets).

---

## Optimization 4+5: Content dedup + source priority

### Algorithm: Jaro-Winkler + Selective Guards

```
normalize(title):
    lowercase, for each char:
      if c is alphanumeric or CJK (\u4e00-\u9fff): keep as-is
      else: replace with space
    collapse whitespace, trim
```

**Core metric: Jaro-Winkler similarity (τ=0.40)**

Standard JW distance (Winkler, 1990):
- Matching window = max(|s1|,|s2|)//2 - 1
- dj = 1/3 × (m/|s1| + m/|s2| + (m-t)/m)
  - m = matching characters within window
  - t = transpositions / 2
- dw = dj + l·p·(1-dj) where l = min(common_prefix_len, 4), p = 0.1
- Returns score in [0,1]; 0 for strings < 4 chars

**Guards** (applied after JW check, skip dedup when guard fires):

| Guard | Condition |
|-------|-----------|
| Short title | `min(len(a), len(b)) < 8` |
| Number mismatch | Both have digits AND digit-set intersection is empty |
| Entity template | JW ≥ 0.88 AND first 2 CJK chars differ |

Guard details:
- **Number guard**: extract contiguous digit runs; if both strings have non-empty digit sets AND zero intersection → skip. Correctly allows "涨25个基点↔加息25个基点" (shared "25") while blocking "iPhone 17↔18" and "沪指涨1.5%↔深成指涨2.1%".
- **Entity guard**: JW ≥ 0.88 ensures template substitution (北京 vs 上海, JW=0.833 < 0.88 → passes) while abbreviation (摩根士丹利↔大摩, JW=0.864 < 0.88 → passes). Threshold 0.88 is the best trade-off; TC18 (北京↔上海) remains a known FP.

**Source priority** (tiebreaker when two items match):

| Priority | Source |
|----------|--------|
| 100 | `xinhua` |
| 90 | `people` |
| 80 | `eastmoney` |
| 70 | `sina` |
| 60 | `rss` |
| 50 | `finnhub` |
| 40 | `googlenews` |
| 30 | `sec` |
| 20 | `gdelt` |
| 10 | `yahoo` |

Base name match (e.g. `"rss/cnbc"` → `"rss"` priority 60). Unknown → 0.

### Research summary

2-round agent-based evaluation on 20 CN/EN news pairs across 10+ algorithms and 7 ensemble strategies.

**Round 1: single algorithms (τ=0.40)**

| Algo | F1 | Key weakness |
|------|----|-------------|
| Dice 4-gram | 0.53 | Zero intersection on synonym substitution |
| Multi-gram weighted | 0.53 | Same as Dice |
| Number-stripped Dice | 0.44 | Worse |
| Dice + Word Token hybrid | 0.53 | No jieba available |
| **Jaro-Winkler** | **0.82** | FPs on entity/number substitution |
| LCS ratio | 0.72 | Misses TC14/TC15 |
| Levenshtein ratio | 0.64 | Not robust to reordering |
| Token Sort Ratio | 0.55 | Too many misses |

**Round 2: ensemble strategies**

| Strategy | F1 | Verdict |
|----------|----|---------|
| Weighted Voting | 0.75 | Too many FPs |
| Composite Avg | 0.75 | No improvement |
| Two-Tier Scoring | 0.75 | Same |
| JW + Hard Guards | 0.82 | Same as plain JW |
| Max-of-N | 0.72 | Too optimistic |
| Min-of-N | 0.60 | Too pessimistic |
| Agreement Consensus | 0.72 | Mediocre |
| **JW + Selective Guards** | **0.88** | **Winner** |

**Remaining errors** (3/20, acceptable):

| TC | A | B | JW | Issue |
|----|---|----|----|-------|
| TC16 | "US Dollar strengthens vs Yen" | "Dollar index rises" | ~0.5 | Semantic distinction, same keywords |
| TC18 | "北京发布楼市新政" | "上海发布楼市新政" | 0.833 | Entity swap below guard threshold |
| TC10 | "全线上扬" | "集体走强" | 0.0 | Zero char overlap, needs synonym dict |

Decision: synonym map skipped (cost > benefit for 1 remaining FN).

---

## ContentNormalizeProcessor (Processor layer)

### Design

| Aspect | Decision |
|--------|----------|
| Dependencies | Pure jsoup (already in project), no new deps |
| Location | `.../news/processor/ContentNormalizeProcessor.kt` |
| Rate limiting | Single `RateLimiter` shared across all body fetches (1s interval + 300ms jitter, matching current max throttle). All body fetches from any source go through this one limiter. |
| HTML detection | `content.startsWith("<") || (content.contains("<") && content.contains(">"))` — simple heuristic |
| Body extraction | CSS selectors (expanded) → text-density fallback → null |
| Text-density fallback | Collect `<p>` elements → walk to container with ≥2 paragraphs → score = text_len × (1 - link_density) → pick best |
| Output format | Always Markdown via `ArticleMarkdownRenderer` |
| Summary algorithm | First non-empty line of clean Markdown content, max 120 chars, append "..." if truncated |
| Enrichment failure | Keep original `content` field (degrade gracefully, collector's value acts as fallback) |

### CSS selectors (expanded for CSS Modules)

```kotlin
val CONTENT_SELECTORS = listOf(
    // Semantic tags
    "article", "main",
    // Common IDs and classes
    "#article-body", ".article-body", ".article__body",
    ".story-body", ".story-body-text", "#story-body",
    ".post-content", ".post-body", ".entry-content", ".single-post",
    // Content-wrapper IDs and classes
    "#content", ".content",
    // Substring matchers for CSS Modules hash classes
    "[class*=article-body]", "[class*=article_body]",
    "[class*=story-body]", "[class*=post-content]",
    "[class*=entry-content]", "[class*=content-body]",
    "[class*=article-content]",
)
```

### Noise removal

```kotlin
val NOISE_SELECTOR =
    "script, style, nav, header, footer, aside, form, figure, " +
    ".ad, .advertisement, .newsletter, .related, .share, .social, .subscribe"
```

### Rate limiting

Currently each client has its own `RateLimiter` for body fetches (RSS: 1s+300ms, GDELT: 1s+300ms, etc.). ContentNormalizeProcessor consolidates to a single shared rate limiter at the same cadence. Source API fetch rate limiters (for feed listing pages) stay in each collector.

### Sina side effect

Currently Sina uses `intro` field as content, which contains platform ads. After restructure, Sina collector sets content = intro (as placeholder), and ContentNormalizeProcessor sees it has a URL → fetches the real article page → extracts clean body → renders Markdown. The intro ads never reach storage.

**Fallback**: if the page fetch fails, ContentNormalizeProcessor keeps the original raw intro as content. This is slightly worse than the current `toParagraphs()` hack (which at least pseudo-paragraphed the intro). Acceptable because failures are rare (individual article page, not high-traffic API).

---

## Edge cases

| Case | Handling |
|------|----------|
| Blacklist empty | No-op, all items pass |
| ContentDedup ≤1 item | No-op |
| Title < 8 chars | Skip similarity check |
| Title null/empty | Skipped by similarity check |
| Unknown source priority | Default 0 (lowest) |
| Same priority items duplicated | Keep earlier `publishedAt` |
| All items filtered out | `store()` no-ops on empty list |
| ContentNormalizeProcessor body fetch fails (HTTP error, timeout) | Keep original `content` (graceful degradation) |
| ContentNormalizeProcessor fetch returns empty body | Same degradation |
| ContentNormalizeProcessor input is plain text | Skip extraction (no-op on content, generate summary) |
| Collector content is null | Treat as empty → fetch from URL if available, else skip |
| NewsAdvisorTool (Agent) | Goes through same `NewsAggregator` pipeline |

---

## Volume estimate

| Measure | Reduction | Notes |
|---------|-----------|-------|
| Frequency 30min→2h | 4× | 48→12 runs/day |
| Limit 20→8 per category | 2.5× | Per-run cap |
| Keyword blacklist | ~1.1× | Variable by source |
| Content dedup | ~1.3× | Google News/GDELT/RSS overlap |
| **Combined** | **~10×** | **>7,000→~500-800 items/day** |

**Body fetch bandwidth**: after filter+dedup+take(8), ~10-20 survivors/run × 12 runs/day = **120-240 body HTTP fetches/day**. Negligible.

---

## File changes

### New

| File | Content |
|------|---------|
| `.../news/filter/NewsFilter.kt` | Interface: `fun filter(items): List<MarketNews>` |
| `.../news/filter/NoiseKeywordFilter.kt` | Keyword blacklist filter |
| `.../news/filter/ContentDedupFilter.kt` | JW + guards + source priority |
| `.../news/processor/ContentNormalizeProcessor.kt` | Body extraction + HTML→MD + summary generation |

### Modified

| File | Change |
|------|--------|
| `.../news/schedule/NewsCollectScheduler.kt` | SpEL cron `0 0 */2 * * ?`, DEFAULT_LIMIT 20→8 |
| `.../news/collector/NewsAggregator.kt` | Inject `List<NewsFilter>` + `ContentNormalizeProcessor`, orchestrate Collector→Filter→Processor→ingest |
| `.../collector/MarketSourceConfigKeys.kt` | Add `market.news.filter.noise-keywords` |

### Cleaned up (remove duplicated code)

| File | Remove |
|------|--------|
| `.../rss/RssNewsClient.kt` | `extractContent()`, `fetchArticleContent()`, `CONTENT_SELECTORS`, `NOISE_SELECTOR`, `MIN_CONTENT_LENGTH` |
| `.../rss/RssNewsCollector.kt` | `enrichContent()`, `stripHtml()`, `summarize()` |
| `.../gdelt/GdeltClient.kt` | `extractContent()`, `fetchArticleContent()`, content fetch rate limiter |
| `.../gdelt/GdeltNewsCollector.kt` | `enrichContent()` |
| `.../googlenews/GoogleNewsClient.kt` | `extractContent()`, `fetchArticleContent()`, `CONTENT_SELECTORS`, `NOISE_SELECTOR` |
| `.../googlenews/GoogleNewsCollector.kt` | `enrichContent()` |
| `.../eastmoney/EastMoneyNewsClient.kt` | `extractContent()`, `fetchArticleContent()`, `CONTENT_SELECTORS`, `NOISE_SELECTOR` |
| `.../eastmoney/EastMoneyNewsCollector.kt` | `enrichContent()` |
| `.../sina/SinaNewsClient.kt` | `extractContent()`, `fetchArticleContent()` |
| `.../sina/SinaNewsCollector.kt` | `enrichContent()`, `summarize()` |
| `.../sina/SinaNewsParser.kt` | `toParagraphs()`, regex | 
| `.../people/PeopleNewsClient.kt` | `extractContent()`, `fetchArticleContent()`, `CONTENT_SELECTORS` |
| `.../people/PeopleNewsCollector.kt` | `summarize()` |
| `.../xinhua/XinhuaNewsClient.kt` | `extractContent()`, `fetchArticleContent()`, `CONTENT_SELECTORS` |
| `.../xinhua/XinhuaNewsCollector.kt` | `summarize()` |
| `.../yahoo/YahooNewsCollector.kt` | `stripHtml()`, `summarize()` |

### No changes

| File | Reason |
|------|--------|
| `NewsAdvisorTool` | Goes through same `NewsAggregator` |
| `NewsIngestionImpl` | Receives already-filtered data |
| `MarketNewsQueryImpl` / `NewsController` | Read-only |
| `ArticleMarkdownRenderer` | Used by ContentNormalizeProcessor |
| `FinnHubNewsCollector` | Already clean |
| `SecEdgarNewsCollector` | Already clean |

---

## TODO

- [ ] Create `NewsFilter` interface (package `filter/`)
- [ ] Create `NoiseKeywordFilter` (package `filter/`)
- [ ] Create `ContentDedupFilter` (JW + guards + source priority, package `filter/`)
- [ ] Create `ContentNormalizeProcessor` (expanded selectors + density fallback + rate limiter, package `processor/`)
- [ ] Modify `NewsCollectScheduler` — SpEL cron + DEFAULT_LIMIT 8
- [ ] Modify `NewsAggregator` — inject filters + normalizer, reorder pipeline
- [ ] Add `market.news.filter.noise-keywords` to `MarketSourceConfigKeys`
- [ ] Clean up all collectors (remove `extractContent`, `fetchArticleContent`, `enrichContent`, `summarize`, `stripHtml`)
- [ ] Verify `MarketNews` non-nullable `content`/`summary` contract still holds for all collectors
- [ ] Run `./gradlew compileKotlin` to verify
- [ ] Archive this workflow on completion
