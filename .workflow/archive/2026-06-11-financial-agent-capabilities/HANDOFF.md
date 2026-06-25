# Financial Agent Capabilities - HANDOFF

> 2026-06-11. Continues the market refactor + round-2 work (both archived). Focus now: deepen the
> product into a real financial advisor agent (analysis, proactivity, breadth) plus finish the
> frontend wiring for the agent-experience backend that already landed.

## Done so far (compiles green; archived workflows hold the detail)

**Market refactor (archived 2026-06-10-market-module-refactor):**
- Unified `InstrumentId` (canonical `TYPE.code`), dual-key entities (Long id + resourceId),
  `code` column stores canonical. Collectors merged into `EastMoneyMarketCollector` + capability
  routing in `CollectorRegistry` (quoteCollector/candleCollector). Forex, Sina HK realtime,
  domestic + global futures (FUTURES / FUTURES_GLOBAL). Currency conversion end to end
  (`ExchangeRateProvider`, holdings store native currency + locked fx_rate, portfolio rolls up in
  display currency). News body now real Markdown via jsoup + `ArticleMarkdownRenderer`. Scheduler
  abstraction `IsolatedCollection`. FundNetValue deleted. IdentifierGenerator -> ResourceIdGenerator
  in market/macro.
- Chart range/period (`MarketQuery.candles(symbol, period, start, end, type)` + REST params),
  gain/loss calendar (`MarketQuery.dailyChanges` + `GET /market/calendar/{symbol}`).
- Agent tools refactored to `XxxAdvisorTool : AdvisorTool`, merged HK/US/CN/futures into
  `MarketAdvisorTool.quote/dailyCloses/gainLossCalendar/priceOnDate` (progressive disclosure),
  `InvestmentAdvisorProducer` injects `List<AdvisorTool>`.

**Backend gaps (archived frontend-redesign-backend-gaps):** admin enable/role, holding sell
(`PUT /portfolio/holdings/{symbol}`), `totalProfitLossPercent`, news search endpoint.

**Frontend (round 2):** shadcn-vue throughout, settings center, Markdown news rendering,
lightweight-charts interactive chart, holdings Today/Total toggle, add/reduce with currency + buyDate,
vertical-scrolling navbar marquee.

**Two bugs fixed:**
1. "Uncollected instrument returns no data" - root cause: `resolveId` returned null for a bare,
   never-stored symbol with no type, so the fetch-and-store fallback never ran. Fixed: `resolveId`
   now falls back to `InstrumentDiscovery` to derive the type, so on-demand pricing works.
   (`MarketQueryImpl.discoverId`.)
2. "News content == summary" - root cause: EastMoney detail page does an http->https 302 the shared
   RestClient won't follow, so body was empty and silently fell back to summary. Fixed: force https +
   html Accept header + multi-selector fallback in `EastMoneyNewsClient`.

**Agent experience (R3-1/2/3, backend done this session):**
- Ask with context: `ChatRequest.context` -> `AdvisoryService.buildInput` prepends page context.
- Investment profile: `UserPreference` gained riskTolerance/investmentHorizon/investmentGoal
  (+ entity columns, baseline, `UserPreferenceProvider.setProfile`, `PUT /me/profile`).
  `SystemPromptProvider` injects `{{profile}}`; prompt personalizes + asks instead of assuming.
- Explainability: system prompt now requires citing each number's as-of date/time.

## Remaining (this workflow) - see TODO.md

Priority order set by user: Agent experience first (now backend-done, needs frontend), then analysis,
then proactivity, then breadth.

- **Frontend wiring (agent experience tail):** send page context in the Ask bar; settings center
  inputs for the investment profile (`PUT /me/profile`).
- **R3-4 Technical indicators** (MA/EMA/MACD/RSI/KDJ/Bollinger) - pure calc over candles.
- **R3-5 Fundamentals/financials** (PE/PB/ROE/revenue/profit) - new AKShare-sourced collector.
- **R3-6 Price alerts** - user-set conditions, scheduler checks, makes the agent proactive.
- **R3-7 Portfolio risk** (volatility/max drawdown/Sharpe/concentration/correlation).
- **R3-8 Daily brief** - scheduled per-user summary (holdings + news + alerts).
- **R3-9 CRYPTO** - enum exists, no collector; implement or remove to avoid mis-routing.
- **R3-10 Money flow / sectors / dragon-tiger** - A-share-specific AKShare data.

## Conventions (memory in .agents/memory/)
- Reply to user in Chinese. Code: English, ASCII, one class per file, blocks always braced+multiline,
  KDoc multi-line, no FQN in bodies.
- Avoid generic `Service`/`Manager` names; beans must be interface + impl; don't over-create beans.
- Frontend: shadcn-vue only; lightweight-charts for price charts; markdown-it for news.
- Instrument id: canonical `TYPE.code` end to end. Refs: `/tmp/lampray`, `/tmp/AKShare`.

## Build
Backend `./gradlew compileKotlin compileJava` green. Frontend `pnpm vue-tsc --noEmit` green
(9 pre-existing unrelated build-mode errors in @tanstack/vue-table + unused vars).
