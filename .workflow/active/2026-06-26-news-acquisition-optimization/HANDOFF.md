# News Acquisition Optimization

> 2026-06-26. Reduce news collection volume by ~10x while keeping agent coverage.
>
> Background: 10 sources × 8 categories × 30-min interval = ~7,680 items/day theoretical max. Major waste: cross-source duplicates (same event, different outlet) and non-financial noise.

---

## Overview: pipeline restructure + quality-first collection reduction

| # | Optimization | Scope | Status |
|---|-------------|-------|--------|
| 1 | Schedule: fixed 30min -> 2h | `NewsCollectScheduler` | Implemented |
| 2 | Per-category limit: 20 -> 8 | `NewsCollectScheduler` / `NewsLimitStage` | Implemented |
| 3 | Full pipeline orchestration | `NewsPipeline` + ordered stages | Implemented |
| 4 | Content dedup (JW + guards) | `NewsDeduplicationStage` | Implemented |
| 5 | Readability-style content extraction | `NewsContentExtractor` | Implemented |
| 6 | Content quality gate instead of mechanical keyword blacklist | `NewsContentQualityStage` | Implemented |

All optimizations apply to **both** scheduled collection and Agent on-demand (`NewsAdvisorTool`), since both go through `NewsAggregator` -> `NewsPipeline`.

---

## Pipeline

### Layer model

```
┌─────────────────────────────────────────────────────┐
│  NewsCollectorStage                                  │
│  Parse source feeds/APIs into bounded candidates     │
└─────────────────────────────────────────────────────┘
                          │
                          ▼
┌─────────────────────────────────────────────────────┐
│  NewsDeduplicationStage                              │
│  URL dedup + conservative title similarity           │
└─────────────────────────────────────────────────────┘
                          │
                          ▼
            take(limit)  ← only ~8 items survive
                          │
                          ▼
┌─────────────────────────────────────────────────────┐
│  NewsLimitStage                                      │
│  Final caller-visible cap after dedup                │
└─────────────────────────────────────────────────────┘
                          │
                          ▼
┌─────────────────────────────────────────────────────┐
│  NewsContentProcessingStage                         │
│  One HTTP fetch per survivor; Readability-style DOM  │
│  scoring → Markdown + summary                       │
└─────────────────────────────────────────────────────┘
                          │
                          ▼
┌─────────────────────────────────────────────────────┐
│  NewsContentQualityStage                            │
│  Article-like body quality gate, promo/junk removal │
└─────────────────────────────────────────────────────┘
                          │
                          ▼
                      ingest
```

### Data lifecycle (what each field looks like at each layer)

| Layer | `title` | `content` | `summary` |
|-------|---------|-----------|-----------|
| **Collector output** | Feed/API headline | Candidate snippet, plain text, or fallback title | Placeholder from snippet/title |
| **Dedup input** | Same | Same | Same |
| `NewsDeduplicationStage` | **Matched** (URL + title) | Untouched | Untouched |
| `NewsLimitStage` | Untouched | Untouched | Untouched |
| `NewsContentProcessingStage` | Untouched | **URL body -> Readability-style extraction -> Markdown** | **Generated from clean content** |
| `NewsContentQualityStage` | Checked | Checked for article-like quality | Untouched |
| **Ingest** | Stored | Stored | Stored |

### What each collector outputs as `content`

| Collector | Raw input | `content` after collector | Pipeline action |
|-----------|-----------|--------------------------|-----------------|
| Rss | RSS XML `<description>` | Cleaned snippet or title | Fetch final URL body -> Markdown |
| Gdelt | GDELT API summary/title | Cleaned snippet or title | Fetch final URL body -> Markdown |
| GoogleNews | RSS `<description>` | Cleaned snippet or title | Fetch final URL body -> Markdown |
| EastMoney | API JSON summary/title | Cleaned snippet or title | Fetch final URL body -> Markdown |
| Sina | Feed JSON `intro` | Cleaned snippet or title | Fetch final URL body -> Markdown |
| People | Channel listing title/link | Title fallback | Fetch final URL body -> Markdown |
| Xinhua | Channel listing title/link | Title fallback | Fetch final URL body -> Markdown |
| Yahoo | RSS `<description>` | Cleaned snippet or title | Fetch final URL body -> Markdown |
| Finnhub | API JSON summary text | API summary text | Quality gate accepts trusted summary source when full body is unavailable |
| SecEdgar | EDGAR filing text | Filing text | Quality gate accepts trusted summary source when full body is unavailable |

---

## Optimization 1: Schedule reduction

| Parameter | Before | After |
|-----------|--------|-------|
| Frequency | `0 */30 * * * ?` | `0 0 */2 * * ?` fixed in scheduler |
| Reduction | — | 4× (48→12 runs/day) |

---

## Optimization 2: Per-category limit

| Parameter | Before | After |
|-----------|--------|-------|
| Per-category limit | 20 | 8 |
| Note | Per-run cap, applies after mergeAndSort + filters | Combined with frequency: 12 runs × 8 items × avg 6 categories ≈ 576 items/day max |

**Move from per-collector to pipeline-level**: currently `limit` parameter is passed to each collector's `fetchCategoryNews(category, limit)`. After restructure, `NewsAggregator` asks each source for a bounded candidate window larger than the final limit, then applies the hard `take(limit)` only after merge, filtering and deduplication. Each collector still keeps its own `MAX_ITEMS` ceiling (50-100) to bound initial feed fetch.

---

## Optimization 3: content quality gate

The original keyword blacklist plan was rejected as too mechanical and hard to maintain. The implemented gate runs after body extraction and checks readable article quality instead: non-empty title/body, minimum body length, meaningful character variety, trusted short-summary exceptions for sources that do not expose full bodies, and a small hard-coded guard for obvious promotions.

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

**Core metric: Jaro-Winkler similarity (default threshold 0.85)**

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

## News content processing (processor stage)

### Design

| Aspect | Decision |
|--------|----------|
| Dependencies | Pure jsoup (already in project), no new deps |
| Location | `.../news/pipeline/NewsContentProcessingStage.kt`, `.../news/processor/NewsContentExtractor.kt` |
| Rate limiting | Single `RateLimiter` shared across all body fetches (1s interval + 300ms jitter, matching current max throttle). All body fetches from any source go through this one limiter. |
| HTML detection | `content.startsWith("<") || (content.contains("<") && content.contains(">"))` — simple heuristic |
| Body extraction | Readability-style paragraph scoring + selectors + text-density fallback |
| Text-density fallback | Collect `<p>` elements → walk to container with ≥2 paragraphs → score = text_len × (1 - link_density) → pick best |
| Output format | Always Markdown via `NewsMarkdownRenderer` |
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

Body fetches are consolidated in `NewsContentProcessingStage` with one shared limiter. Source API/feed request limiters stay in their collectors/clients.

### Sina side effect

Currently Sina uses the `intro` field as a candidate snippet, which can contain platform ads. In the pipeline design, `NewsContentProcessingStage` fetches the real article page for final selected items, extracts the clean body, and renders Markdown. The intro snippet is only a fallback, not the preferred stored body.

**Fallback**: if the page fetch fails or extraction returns no useful body, the stage keeps the candidate snippet/title so ingestion remains resilient. The later quality gate may still drop the item if the fallback is too weak.

---

## Edge cases

| Case | Handling |
|------|----------|
| Quality guard sees trusted summary source | Accept when summary/body is short but source is reliable |
| Content dedup ≤1 item | No-op |
| Title < 8 chars | Skip similarity check |
| Title null/empty | Skipped by similarity check |
| Unknown source priority | Default 0 (lowest) |
| Same priority items duplicated | Keep earlier `publishedAt` |
| All items filtered out | `store()` no-ops on empty list |
| `NewsContentProcessingStage` body fetch fails (HTTP error, timeout) | Keep original `content` (graceful degradation) |
| `NewsContentProcessingStage` fetch returns empty body | Same degradation; quality gate may drop it |
| Collector content is blank | Use title fallback before processing |
| NewsAdvisorTool (Agent) | Goes through same `NewsAggregator` pipeline |

---

## Volume estimate

| Measure | Reduction | Notes |
|---------|-----------|-------|
| Frequency 30min→2h | 4× | 48→12 runs/day |
| Limit 20→8 per category | 2.5× | Per-run cap |
| Content quality gate | ~1.1× | Variable by source |
| Content dedup | ~1.3× | Google News/GDELT/RSS overlap |
| **Combined** | **~10×** | **>7,000→~500-800 items/day** |

**Body fetch bandwidth**: after filter+dedup+take(8), ~10-20 survivors/run x 12 runs/day = **120-240 body HTTP fetches/day**. Negligible.

---

## File changes

### New

| File | Content |
|------|---------|
| `.../news/pipeline/NewsPipeline.kt` | Ordered Collector -> Filter -> Processor pipeline runner |
| `.../news/pipeline/NewsPipelineStage.kt` | Pipeline stage interface |
| `.../news/pipeline/NewsCollectorStage.kt` | Collector fan-out stage |
| `.../news/pipeline/NewsDeduplicationStage.kt` | JW + guards + source priority |
| `.../news/pipeline/NewsLimitStage.kt` | Final limit stage |
| `.../news/pipeline/NewsContentProcessingStage.kt` | Body fetch + summary generation stage |
| `.../news/pipeline/NewsContentQualityStage.kt` | Readability/content quality gate |
| `.../news/processor/NewsContentExtractor.kt` | Readability-style HTML extraction |
| `.../news/processor/NewsMarkdownRenderer.kt` | DOM-to-Markdown renderer |

### Modified

| File | Change |
|------|--------|
| `.../news/schedule/NewsCollectScheduler.kt` | fixed cron `0 0 */2 * * ?`, DEFAULT_LIMIT 20 -> 8 |
| `.../news/collector/NewsAggregator.kt` | Delegate to `NewsPipeline`, keep only persistence boundary |

### Cleaned up

| Area | Result |
|------|--------|
| RSS/GDELT/Google/EastMoney/Sina/People/Xinhua/Yahoo clients | Source-specific article body readers were removed; clients now fetch only feeds, APIs, or listing pages. |
| Source collectors | Source-local article enrichment and summary generation were removed; collectors now emit bounded candidates with safe snippets or title fallbacks. |
| HTML-to-Markdown rendering | The old source-specific renderer was replaced by shared `NewsMarkdownRenderer`. |
| Text cleanup | Source-local snippet cleanup moved into `NewsSnippetCleaner` and shared text normalization utilities. |

### No changes

| File | Reason |
|------|--------|
| `NewsAdvisorTool` | Goes through same `NewsAggregator` |
| `NewsIngestionImpl` | Receives already-filtered data |
| `MarketNewsQueryImpl` / `NewsController` | Read-only |
| `NewsMarkdownRenderer` | Used by `NewsContentExtractor` |
| `FinnHubNewsCollector` | Already clean |
| `SecEdgarNewsCollector` | Already clean |

---

## TODO

- [x] Create `NewsPipeline` and ordered `NewsPipelineStage` implementations
- [x] Create `NewsDeduplicationStage` (JW + guards + source priority)
- [x] Create `NewsContentProcessingStage` + `NewsContentExtractor` (Readability-style scoring + rate limiter)
- [x] Create `NewsContentQualityStage` (article-like quality gate)
- [x] Modify `NewsCollectScheduler` — fixed 2h cron + DEFAULT_LIMIT 8
- [x] Modify `NewsAggregator` — delegate pipeline, keep persistence boundary
- [x] Clean up collectors/clients so source-specific article enrichment and summary generation are no longer duplicated
- [x] Verify `MarketNews` non-nullable `content`/`summary` contract still holds for all collectors
- [x] Run `./gradlew :market:market-service:compileKotlin` to verify
- [ ] Archive this workflow on completion
