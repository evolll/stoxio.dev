---
name: overseas-sources-design
description: Design decisions for overseas data/news sources — instrument name i18n, news content storage, scraping compliance
metadata:
  type: project
---

# Overseas Sources — Design Decisions (2026-06-14)

Extends [data-source-reachability.md](data-source-reachability.md). Records direction-of-travel
choices made while adding overseas market/news sources; not all implemented yet (i18n is deferred).

## Instrument name internationalization (DEFERRED — plan only)

**Problem:** `Instrument.name` / `InstrumentEntity.name` / `Quote` carry a SINGLE `name` field, so a
symbol's name language depends on whichever collector landed it first and who overwrote whom. A US
stock via EastMoney → Chinese ("苹果"); via FinnHub → just the ticker (FinnHub `/quote` has no name);
via Yahoo → English ("Apple Inc."). Uncontrolled.

**Chosen direction — Plan A (do first when implementing):** structured multi-language name held in
the existing `meta` map (no schema change to start), e.g. `nameI18n = { "zh": "苹果公司", "en":
"Apple Inc." }`. Keep `name` as the backward-compatible primary.
- Collectors fill their own language slot and COMPLEMENT rather than overwrite: Yahoo → `en`,
  EastMoney → `zh`, FinnHub `/search` can backfill `en`.
- API boundary picks by user locale: `InstrumentView.from(instrument, locale)`, fallback to `name`.
  Frontend already has vue-i18n (`en` / `zh-Hans`); the name just arrives pre-resolved.

**Plan B (later, if A insufficient):** dedicated `instrument_name (instrument_id, locale, name,
source)` one-to-many table. For HK traditional/simplified, Japanese names, multilingual name search.

**Do NOT:** put instrument names in vue-i18n locale files (names are dynamic data, not finite UI
strings); do NOT translate names live on the frontend (not authoritative, costs money).
Frontend i18n today: `frontend/src/i18n/` with `en` + `zh-Hans`, UI strings only.

## News full-text content storage (already works for scheduled path)

**Goal:** store article BODY so we don't re-fetch on every query.
- `MarketNewsEntity.content` is `@Lob` (full body) + `summary` (length 2000). `NewsCollectScheduler`
  persists content on the scheduled path. ✅ Already storing.
- **Gap to close:** the agent's on-demand fallback (`NewsAdvisorTool` → `collectorFor(...).fetchStockNews`
  when DB empty) fetches body but does NOT persist it, so the next query re-fetches. When implementing
  more sources, route on-demand fetches through a persist step too (mirror the scheduler), so a body
  fetched once is stored once. Dedup is by URL (UNIQUE constraint), so re-persist is idempotent.

## Scraping compliance & anti-blocking (HARD rules for scrape-type sources)

Prefer official API/RSS over scraping ALWAYS (FinnHub, SEC EDGAR, FRED, GDELT, Reuters/CNBC RSS are
public-for-consumption → compliant, stable, hard to block). Scrape (e.g. Google News landing-page
body) only when no API/RSS exists, under these guardrails:
- Per-domain throttle (EastMoney has 200ms; give each overseas host its own, never blast concurrently).
- Reuse Chrome fingerprint in `MarketHttpConfiguration` (already present).
- `SourceHealthMonitor` circuit-break + cooldown on failure (already wired into overseas collectors).
- Cache-first: news is persisted + URL-deduped, minimizing re-hits.
- ALWAYS keep `MarketNews.url` + `source` and link back to the original (never pass off as original).
- Respect robots; do NOT defeat WAF/captcha on sites that explicitly refuse. This is exactly why the
  plan SKIPS direct Bloomberg/Reuters and reaches them via Google News RSS instead — compliant + unblocked.
