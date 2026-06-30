# Board Redesign — Self-Owned Unified Classification

> 2026-06-29. Result of a domain-modeling / grilling session. Replaces the current flat board ingestion with a multi-source automated pipeline.

## Problem

Current board system has three issues:
1. Too many boards (72 for some stocks), most are noise (style factors, index memberships, trading mechanisms, regional tags)
2. Different sources have incompatible taxonomies (EastMoney BK vs. Sina nodes), merged conservatively with no fuzzy matching
3. No cross-region support (CN only, US/HK stocks show no boards)

## Design Decisions

### Data Sources and Roles

| Source | Role | Region | Access |
|--------|------|--------|--------|
| SWS (申万行业分类) | **Canonical industry backbone (seed)** | CN | Official downloadable XLSX/CSV classification table |
| TDX (通达信) | Industry + concept supplement | CN + partial HK | `tdx.com.cn` board data files, downloadable |
| EastMoney BK | Auxiliary stock→board membership | CN | Existing F10 endpoint (`emweb.../PC_HSF10/CoreConception/PageAjax`) |
| Sina | Low-priority supplement | CN | Existing, kept for coverage but compliance-uncertain |
| FMP | US/HK industry classification | US + HK | Free API key, `/profile` endpoint, 250 req/day |

### Storage Schema

Three pure-SQL tables (no JSON, no dialect-specific features):

**`board`**
```sql
id            VARCHAR(64) PK        -- ULID, e.g. "BOARD_01HXYZ..."
type          VARCHAR(16) NOT NULL  -- INDUSTRY / CONCEPT
region        VARCHAR(8) NOT NULL   -- CN / HK / US
level         INT?                  -- 申万 level: 1/2/3, NULL for non-申万
parent_id     VARCHAR(64)?          -- FK → board.id (hierarchy, e.g. 二级→一级)
category_id   VARCHAR(64)?          -- FK → board_category.id (跨区域聚合)
created_at    TIMESTAMP NOT NULL
updated_at    TIMESTAMP NOT NULL
```

**`board_i18n`**
```sql
board_id      VARCHAR(64) FK NOT NULL
locale        VARCHAR(8) NOT NULL   -- "zh" / "en"
name          VARCHAR(256) NOT NULL -- "电子" / "Electronics"
UNIQUE(board_id, locale)
```

**`board_source_mapping`**
```sql
board_id      VARCHAR(64) FK NOT NULL
source_name   VARCHAR(32) NOT NULL  -- "sws" / "tdx" / "fmp" / "eastmoney" / "sina"
source_code   VARCHAR(128) NOT NULL -- "610000" / "BK0438" / "Technology"
UNIQUE(source_name, source_code)
```

### Board ID

ULID, generated at creation time, never changes. Not derived from name or any source code.

### Board Hierarchy

申万 has three levels (一级/二级/三级). `parent_id` on `board` tracks this:
- `parent_id = NULL` → 一级行业
- `parent_id → 一级` → 二级行业
- `parent_id → 二级` → 三级行业

### Cross-Region Aggregation

`board_category` table (auto-merge by name normalization):

```sql
board_category
────────────────────────────────
id      VARCHAR(64) PK -- ULID
```

```sql
board_category_i18n
────────────────────────────────
category_id   VARCHAR(64) FK
locale        VARCHAR(8)
name          VARCHAR(256)
UNIQUE(category_id, locale)
```

Example mappings (auto-derived):
| Category | Boards |
|----------|--------|
| 科技 / Technology | 电子(CN), 计算机(CN), Technology(US), Technology(HK) |
| 医药 / Healthcare | 医药生物(CN), Healthcare(US) |
| 金融 / Financials | 银行(CN), 非银金融(CN), Financials(US) |

### Processing Pipeline (Spring `@Scheduled`)

1. **Monthly**: Download 申万 classification table → upsert `board` + `board_i18n` + `board_source_mapping`
2. **Monthly**: Download 通达信 board files → name normalization → merge (same name→match, new name→create `CONCEPT`)
3. **On-demand (lazy)**: EastMoney BK per stock → lookup/upsert board via `board_source_mapping`
4. **Monthly**: FMP US/HK stock profiles → create `board` for US/HK region, auto-map to category
5. **Memberships**: 申万 official constituent list + EastMoney F10 supplement

### Name Normalization (Auto-Merge)

Rules applied to all source names before matching:
- Strip trailing "行业/板块/概念/指数/类"
- Full-width → half-width, trim, collapse consecutive spaces
- 申万 name takes priority in conflicts

### Noise Filtering (Auto-Drop)

Sources still return noise (region boards, index memberships, trading mechanisms, style factors). Drop rules:
- Region names ("北京板块") → drop via source-specific rules (Sina `diyu_` prefix, TDX region codes)
- Index/mechanism names ("MSCI中国", "融资融券") → drop via pattern match
- Style/activity names ("近期新高", "趋势股") → drop via pattern match
- <3 constituent stocks → drop

### Frontend Design

Three viewing modes:
1. **Instrument page**: Boards grouped by type (INDUSTRY/CONCEPT), hierarchy shown inline. Region is implicit from the instrument.
2. **Board ranking page**: Three card columns by region (A-share / HK / US), plus a **global aggregation** section showing cross-region categories with their constituent boards and aggregate performance.
3. **Board detail page**: Breadcrumb (parent industry), region label, type label, hierarchy navigation.

### API Endpoints (New)

```text
GET /api/v1/boards/categories          → 跨区域聚合
GET /api/v1/boards/ranking?region=     → 按区域排行
GET /api/v1/boards/{id}                → 板块详情（含 parent/children）
GET /api/v1/boards/search?q=&locale=   → 搜索板块
```

### Languages / i18n

- `board_i18n` stores per-locale name
- Source language preserved: SWS/TDX/EastMoney → Chinese, FMP → English
- Category names bilingual (auto-derived or manually curated for core ~50 categories)
- Frontend picks `name` for current locale via `?locale=` or `Accept-Language`

## Next Steps

1. **Disable current collection**: Add config flag `market.board.collect.enabled=false`, skip `BoardQueryImpl.refresh()` and `BoardDailyScheduler`
2. **Implement pipeline**: TBD
3. **Re-enable** after new pipeline is ready

## Refs

- Grilling session: `.workflow/active/2026-06-29-board-redesign/`
- Domain model: `CONTEXT.md` (TBD)
- ADR: `docs/adr/` (TBD, if any decision is hard-to-reverse/surprising)

## Open Questions (Deferred)

- Board detail trend chart: currently uses EastMoney push2 (blocked headless) or constituent-estimate fallback. New pipeline needs board-level index data.
- FMP rate limit (250/day) needs careful throttling for initial backfill.
