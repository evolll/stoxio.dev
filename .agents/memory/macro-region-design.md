---
name: macro-region-design
description: Macro-economic data is region-scoped (CN/US) — model, collectors, region-required API
metadata:
  type: project
---

# Macro Data Region Design (2026-07-19)

Macro-economic data is scoped by an explicit **region** so the same conceptual indicator (GDP, CPI,
INTEREST_RATE, ...) can be served for more than one country. Region is a first-class dimension, not
folded into the indicator name. China uses EastMoney, ChinaBond, and Jin10; the United States uses FRED, Jin10, and a
World Bank fallback.

## Model (market-api)
- `MacroRegion` enum: `CN, US`.
- `MacroIndicator` is an open-ended, region-independent value object containing only a normalized
  English code. It has no localized label, country-specific mapping, or upstream report metadata.
  `MacroIndicatorCatalog` lists the concepts currently exposed by the product:
  `GDP, CPI, PPI, PMI, RETAIL_SALES, INDUSTRIAL_PRODUCTION, TRADE_BALANCE, FX_RESERVES, NEW_LOANS,
  RESERVE_REQUIREMENT_RATIO, M2, INTEREST_RATE, UNEMPLOYMENT, PAYROLL_EMPLOYMENT,
  INITIAL_UNEMPLOYMENT_CLAIMS, CONSUMER_SENTIMENT, TREASURY_3M, TREASURY_1Y, TREASURY_3Y,
  TREASURY_10Y`.
- Localized indicator labels belong to frontend i18n. Source-specific report names, series IDs, value
  columns, and units remain inside each collector.
- `MacroDataPoint` has `region`. `MacroQuery` methods all take `region` first: `latestValue(region, indicator)`,
  `history(region, indicator, limit)`, `allLatest(region)`.
- `MacroCollector` interface (mirrors NewsCollector): `indicators(region)`, `supports(region, indicator)`,
  `fetch(region, indicator)`, `sourceName`. Pure fetcher — does NOT persist.

## Collectors + registry (market-service)
- `MacroCollectorRegistry` injects `List<MacroCollector>`, unions the declared indicators for a region, and
  picks the first healthy collector supporting a (region, indicator) pair.
- `EastMoneyMacroCollector` (region CN): holds the EastMoney report/value-column/unit map internally;
  `EastMoneyMacroParser.parse(body, indicator, valueColumn, unit)` is now a pure transform tagging region=CN.
  It also supplies CN `RETAIL_SALES`, `NEW_LOANS`, and `RESERVE_REQUIREMENT_RATIO` from the corresponding
  EastMoney reports.
- `FredMacroCollector` (region US): `FredClient` → `api.stlouisfed.org/fred/series/observations`, key-gated by
  `market.source.fred.api-key` (blank → supports=false). Annual GDP is normalized from GDP; monthly
  CPIAUCNS, PPIACO, MRTSSM44X72USN, and INDPRO levels are normalized to year-over-year percentages for
  CPI, PPI, retail sales, and industrial production. Other series include M2→M2SL,
  INTEREST_RATE→FEDFUNDS, UNEMPLOYMENT→UNRATE, PAYROLL_EMPLOYMENT→PAYEMS,
  INITIAL_UNEMPLOYMENT_CLAIMS→ICSA, CONSUMER_SENTIMENT→UMCSENT, TREASURY_3M→DGS3MO, TREASURY_1Y→DGS1,
  TREASURY_3Y→DGS3, TREASURY_10Y→DGS10. It does not provide PMI.
  FRED skips observations with value "." (its missing marker).
- `Jin10MacroCollector` (CN/US): follows the paged `reports/list_v2` feed used by AKShare. It provides US PMI,
  US trade balance, nonfarm payrolls, initial jobless claims, and
  consumer sentiment, plus CN industrial production, trade balance, and foreign-exchange reserves. It paginates
  only through the recent macro window and is source-health monitored.
- `ChinaBondTreasuryYieldCollector` (region CN): ChinaBond history table → 3M/1Y/3Y/10Y treasury yields.
- `NbsUrbanUnemploymentCollector` (region CN): National Bureau of Statistics monthly national urban surveyed
  unemployment rate, aligned to the monthly percentage semantics of US UNRATE.
- `WorldBankMacroCollector` (CN/US fallback): keyless annual nominal GDP in local currency only. Annual CPI or
  unemployment data must not backfill the monthly product indicators.

## Cross-region comparability

- A shared indicator must use the same observation frequency and unit type in every region.
- GDP is annual nominal GDP in local currency. CPI, PPI, retail sales, and industrial production are monthly
  year-over-year percentages. Unemployment is a monthly percentage. PMI is a monthly manufacturing index. Trade balance is
  a monthly USD amount. M2 is a monthly local-currency amount. Treasury tenors are daily percentage yields.
- A fallback with different frequency or transformation semantics is unsupported rather than silently mixed.

## Persistence + scheduling
- `macro_data` table has `region varchar(8)`; uniqueness is `(indicator, region, data_date)`; indexes
  `idx_macro_data_indicator_region` + `..._region_date`. Baseline DDL edited directly (no migration — user
  confirmed no compat requirement). Repository methods all scoped by region.
- `MacroCollectScheduler` iterates each default region over the union of indicators declared by registered
  collectors, routes via the registry (skips unsupported or unhealthy pairs), and OWNS persistence
  (collectors are pure fetchers) — `saveMacroData` remains idempotent.
- `macro_data.indicator` is stored as a string so adding a concept does not require a database enum change;
  reads and writes normalize codes through `MacroIndicator.of`.

## API + agent (region REQUIRED, no default)
- REST: `GET /macro/{region}/indicators/{indicator}`, `.../history`, `GET /macro/{region}`.
  Bad region → `ERROR_ILLEGAL_ARGUMENT`. `MacroDataPointView` has `region`.
- `MacroAdvisorTool` tools `macro_get_latest` and `macro_get_history` take a required `region` @P param ("CN or US").
- Frontend: `macroApi.latest(region)` etc.; `MacroDataPoint` carries the API code as a string; `/macro` provides a
  CN/US region rail, yield curve, coverage table, and per-indicator history. Indicator and region labels are
  resolved through frontend i18n; Dashboard/Portfolio link to it while keeping a compact CN summary.

## Why this shape
The old enum mixed localized names with a closed list of concepts. Splitting the open code value from source
mapping and frontend labels keeps the shared model region-neutral, avoids a database enum migration for every
new concept, and lets a new region or source register a `MacroCollector` without changing callers. See
[data-source-reachability.md].
Related: [overseas-sources-design.md].
