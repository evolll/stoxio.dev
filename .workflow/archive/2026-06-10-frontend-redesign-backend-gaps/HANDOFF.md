# Frontend Redesign Handoff

> 2026-06-10 — Agent-first UI redesign with Robinhood-style design system.

---

## What was done

### Design system
- **CSS theme:** Robinhood-inspired oklch color tokens, light + dark modes, orange-red primary
- **Fonts:** DM Sans (display) + JetBrains Mono (numbers), tabular-nums throughout
- **Cards removed:** Content sections use whitespace + section headers, not bordered cards
- **No shadows:** `box-shadow: none !important` on all card elements

### Layout restructure
- **Agent-first:** `/` route is the AgentChatView — single page, two columns
- **Left column:** Agent conversation with inline instrument/portfolio cards
- **Right column:** Portfolio context (positions + watchlist), collapsible
- **Bottom Ask bar:** Global floating input, works on all pages (except Agent which has its own)
- **Global search:** `⌘K` overlay in App.vue, navigates to `/instrument/:symbol`

### Pages
| Route | Component | Description |
|-------|-----------|-------------|
| `/` | `AgentChatView` | Agent conversation + right portfolio panel |
| `/portfolio` | `PortfolioView` | Full-width portfolio: hero summary, chart, macro indicators, positions + watchlist (2-col on lg), news |
| `/instrument/:symbol` | `InstrumentView` | Full-width detail: centered name + price, 400px chart, position management (add/buy/sell/remove), stats, news |
| `/news/:id` | `NewsDetailView` | News article with full content rendering (HTML prose) |
| `/admin/*` | `AdminLayout` + children | Unchanged sidebar layout |

### Components
| Component | Description |
|-----------|-------------|
| `StockListItem.vue` | Unified position/watchlist row. `compact` mode for right panel, `full` for portfolio page. Today/Total P/L toggle. |
| `NewsList.vue` | Expandable news items. Title links to `/news/:id`, chevron expands summary inline. |
| `PriceChart.vue` | Enhanced: hover OHLC tooltip, period selector (1W/1M/3M/1Y), glow line effect |
| `SparkLine.vue` | Mini inline sparkline (48×22 or 36×18) |
| `NewsDetailView.vue` | Full news article page with prose styling |

### i18n
- All hardcoded strings replaced with `t()` calls
- English + Chinese locales fully updated
- New keys: `instrument.yourPosition/noPosition/addHoldings/statistics/open/high/low/volume/shares/avgCost/marketValue/pnl/buy/sell/remove/...`, `dashboard.macroIndicators/viewDetails`, `chat.viewFullPortfolio/viewFullDetails`, `common.today/total/qty/value/askPlaceholder`

### Backend API usage
- **Macro:** `macroApi.latest()` now called in PortfolioView — displays GDP, CPI, PPI, PMI, M2, LPR
- **News detail:** `newsApi.byId(id)` added — fetches full content for `/news/:id`
- **Holding management:** Uses existing `addHolding`/`removeHolding`/`holdings` endpoints. Sell uses remove+recreate workaround.

---

## What still needs backend work

See `TODO.md` in this directory for the full list. Summary:

1. **P0:** Admin user enable/disable/role endpoints (3 missing endpoints)
2. **P0:** Admin user list pagination mismatch
3. **P1:** Portfolio summary `totalProfitLossPercent` field
4. **P1:** Holding update endpoint for sell flow
5. **P1:** News search REST endpoint

---

## Key files

| File | Purpose |
|------|---------|
| `frontend/src/App.vue` | Global Ask bar + Search overlay |
| `frontend/src/views/AgentChatView.vue` | Main agent page |
| `frontend/src/views/PortfolioView.vue` | Portfolio detail page |
| `frontend/src/views/InstrumentView.vue` | Instrument detail page |
| `frontend/src/views/NewsDetailView.vue` | News detail page |
| `frontend/src/components/StockListItem.vue` | Unified stock list item |
| `frontend/src/components/NewsList.vue` | Expandable news list |
| `frontend/src/components/PriceChart.vue` | Interactive price chart |
| `frontend/src/components/SparkLine.vue` | Mini sparkline |
| `frontend/src/assets/index.css` | Design system tokens |
| `frontend/src/router/index.ts` | Route definitions |
| `frontend/src/i18n/locales/en.ts` | English locale |
| `frontend/src/i18n/locales/zh-Hans.ts` | Chinese locale |
