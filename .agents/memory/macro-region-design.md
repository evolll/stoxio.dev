---
name: macro-region-design
description: Macro-economic data is region-scoped (CN/US) — model, collectors, region-required API
metadata:
  type: project
---

# Macro Data Region Design (2026-06-14)

Macro-economic data is scoped by an explicit **region** so the same conceptual indicator (GDP, CPI,
INTEREST_RATE, ...) can be served for more than one country. Region is a first-class dimension, not
folded into the indicator name. China is backed by EastMoney, the United States by FRED.

## Model (market-api)
- `MacroRegion` enum: `CN, US`.
- `MacroIndicator` is now **region-independent** — carries only `displayName`, NOT the old EastMoney
  `reportName`/`valueColumn` (those moved into the EastMoney collector). Set:
  `GDP, CPI, PPI, PMI, M2, INTEREST_RATE, UNEMPLOYMENT, TREASURY_10Y`. `INTEREST_RATE` = CN LPR / US FEDFUNDS.
- `MacroDataPoint` has `region`. `MacroQuery` methods all take `region` first: `latestValue(region, indicator)`,
  `history(region, indicator, limit)`, `allLatest(region)`.
- `MacroCollector` interface (mirrors NewsCollector): `supports(region, indicator)`, `fetch(region, indicator)`,
  `sourceName`. Pure fetcher — does NOT persist.

## Collectors + registry (market-service)
- `MacroCollectorRegistry` injects `List<MacroCollector>`, picks first supporting (region, indicator).
- `EastMoneyMacroCollector` (region CN): holds the EastMoney report/value-column/unit map internally;
  `EastMoneyMacroParser.parse(body, indicator, valueColumn, unit)` is now a pure transform tagging region=CN.
- `FredMacroCollector` (region US): `FredClient` → `api.stlouisfed.org/fred/series/observations`, key-gated by
  `market.source.fred.api-key` (blank → supports=false). Series map: GDP→GDP, CPI→CPIAUCSL, PPI→PPIACO,
  M2→M2SL, INTEREST_RATE→FEDFUNDS, UNEMPLOYMENT→UNRATE, TREASURY_10Y→DGS10. **No US PMI** (no free FRED series).
  Skips observations with value "." (FRED's missing marker).

## Persistence + scheduling
- `macro_data` table has `region varchar(8)`; uniqueness is `(indicator, region, data_date)`; indexes
  `idx_macro_data_indicator_region` + `..._region_date`. Baseline DDL edited directly (no migration — user
  confirmed no compat requirement). Repository methods all scoped by region.
- `MacroCollectScheduler` iterates `regions × indicators` (config `market.macro.regions` default `CN,US` +
  `market.macro.enabled-indicators`), routes via registry (skips unsupported pairs like US PMI), and OWNS
  persistence (collectors are pure fetchers) — generates resourceId + `saveMacroData` idempotent.

## API + agent (region REQUIRED, no default)
- REST: `GET /macro/{region}/indicators/{indicator}`, `.../history`, `GET /macro/{region}`.
  Bad region → `ERROR_ILLEGAL_ARGUMENT`. `MacroDataPointView` has `region`.
- `MacroAdvisorTool` tools `macro_get_latest` and `macro_get_history` take a required `region` @P param ("CN or US").
- Frontend: `macroApi.latest(region)` etc.; `MacroDataPoint` type has `region`; Dashboard/Portfolio pass `'CN'`.

## Why this shape
The old enum hardcoded EastMoney specifics (`RPT_ECONOMY_*`, Chinese names), so it could not serve US data.
Splitting concept from source-mapping + adding region keeps one indicator set shared across countries and
lets a new region = a new `MacroCollector` bean, no caller change. See [data-source-reachability.md].
Related: [overseas-sources-design.md] (name i18n still deferred — `displayName` stays Chinese for now).
