---
name: social-sentiment-sources
description: Social-media sentiment API costs/commercial limits — why social is DEFERRED (not added this phase)
metadata:
  type: project
---

# Social Sentiment Sources — Cost Findings & Deferral (2026-06-14)

**Decision: social platforms are DEFERRED. Not added this phase.** The overseas data + news work and
macro region split shipped; the planned Phase 3 (social) / Phase 4 (agent social tool) stop here for now.

**Why deferred:** unlike news, there is no source that is simultaneously free + commercial-safe + has
real signal volume. Platform is COMMERCIAL (has/will have paid tier), which disqualifies most "free"
social tiers the same way it did Guardian/NYTimes for news.

## API cost / free-tier reality (2025/2026, not re-probed — verify before any future integration)

| Platform | Free-tier limit | Paid floor | Commercial-safe? | Sentiment |
|----------|-----------------|-----------|------------------|-----------|
| StockTwits | ~200 req/hr historically; carries bullish/bearish tags | partner deal | ⚠️ public API tightened, commercial needs partner approval | ✅ built-in |
| Reddit | OAuth 100 QPM/client (10 without) | ~$0.24/1000 calls | ❌ free = NON-COMMERCIAL only (the 2023 Apollo change); commercial needs data licensing | self-compute |
| Twitter / X | effectively can't read (free ~100 reads/mo) | Basic $100/mo (10k reads/mo); Pro $5000/mo | paid only | self-compute |
| Bluesky | AT Protocol fully open, keyless, free | free | ✅ open protocol | self-compute |

## Key takeaways
- **Twitter/X** = paywall for reads ($100/mo floor, meaningful volume $5000/mo). TradingAgents' Twitter
  sentiment source is NOT free-doable — skipping it (as planned) is correct.
- **Reddit** trap is COMMERCIAL terms, not rate limit: free tier is non-commercial-only → compliance risk
  for a commercial product. Same disqualifier class as Guardian/NYTimes.
- **StockTwits** = best technical fit (built-in bullish/bearish, no local scoring) BUT new keys may need
  partner approval; free commercial access unconfirmed — would need a real probe.
- **Bluesky** = only truly free + commercial-safe + keyless, but weak financial-discussion volume → weak signal.

## When resumed
Plan (still valid, in `.workflow/active/2026-06-14-overseas-data-sources/ROADMAP.md` Phase 3): NEW
independent abstraction — `SocialPost` model + `SocialMediaCollector` interface + `SentimentAnalyzer`
seam, parallel to `NewsCollector`, NOT folded into `MarketNews`. That isolation means: start with
StockTwits if commercial access obtainable; swap to paid Reddit/Twitter later by changing impls only,
no upper-layer change. First real step before coding: probe StockTwits free-commercial availability +
Bluesky finance volume. Related: [data-source-reachability.md], [overseas-sources-design.md].
