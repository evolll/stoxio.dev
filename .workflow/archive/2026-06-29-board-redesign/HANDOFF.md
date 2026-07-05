# Board Redesign: Unified Classification And Composition

> 2026-07-04. Updated after design review. This replaces the old flat board ingestion with a
> unified board model plus a reusable instrument composition model.

## Goals

1. Reduce noisy board memberships by moving from source-native boards to self-owned unified boards.
2. Support cross-market board classification without storing region on the board itself.
3. Move fund compositions, ETF compositions, index constituents, and board members into one composition model.
4. Keep table design narrow: only query keys and aggregation fields are columns; provider-specific
   or display-only details stay in metadata objects that are serialized to JSON text at persistence.
5. Keep board trend and ranking by materializing daily board metrics.

## Confirmed Decisions

- Breaking board id migration is allowed. New boards use `Long id` plus external `resource_id` ULID.
- `board.region` is not stored. Region is inferred from constituent instruments.
- `board.name` becomes `display_name`; multilingual labels and aliases stay in `labels` JSON.
- No separate i18n table for the first implementation. A future `board_label` table can be derived
  from `labels` if multilingual search becomes a real query path.
- Do not add `instrument_reference_value` in this pass. NAV, IOPV, and estimates stay computed from
  existing quote/NAV sources plus composition until there is a concrete historical-query need.
- `source_name` is not used as a column name. Use `provider`, and only on source mapping and
  collection snapshot tables.
- `board_membership` and `fund_holding` are migrated into the composition model.
- Sina remains a low-priority supplement, not a trusted canonical source.

## Data Source Suitability

| Source | Role | Status |
|--------|------|--------|
| SWS | Preferred CN industry backbone | Needs implementation-time probe for stable machine-readable official files. |
| TDX | CN concept/industry supplement | Candidate only; do not treat as canonical until probe confirms availability and terms. |
| EastMoney BK | CN auxiliary stock to board membership | Existing reachable F10 source; untyped and noisy. |
| Sina | CN low-priority board/member supplement | Existing reachable source; compliance and noise require low priority. |
| FMP | US/HK profile supplement | Useful but not enough for whole-market backbone on free quota. |
| SEC EDGAR SIC | US official fallback | Suitable official fallback for US classification; requires SIC-to-board mapping seed. |
| HKEX/Hang Seng | HK classification candidate | Needs probe before committing to quality or coverage. |
| CSI | CN index composition | Existing survey says constituent and weight files are reachable; use for index composition. |

## Storage Shape

### `board`

Self-owned classification object. It is not owned by a source and does not store region.

```text
id                    Long PK
resource_id           CIVARCHAR(64) unique, external id
type                  CIVARCHAR(16): INDUSTRY / CONCEPT
parent_resource_id    CIVARCHAR(64), nullable
display_name          CIVARCHAR(128)
labels                text, JSON labels and aliases
created_at            timestamp
updated_at            timestamp
```

### `board_mapping`

External provider codes mapped to unified boards.

```text
id                    Long PK
board_resource_id     CIVARCHAR(64)
provider              CIVARCHAR(32)
code                  CIVARCHAR(128)
payload               text, JSON provider payload
created_at            timestamp
updated_at            timestamp
unique(provider, code)
```

### `composition_snapshot`

One collected or computed owner-to-constituents snapshot. This is where provider belongs because it
describes a batch of facts, not the canonical owner.

```text
id                    Long PK
resource_id           CIVARCHAR(64) unique
owner_type            CIVARCHAR(16): BOARD / INSTRUMENT
owner_resource_id     CIVARCHAR(64): board resource id or canonical instrument id
composition_type      CIVARCHAR(32): BOARD_MEMBER / PORTFOLIO_CONSTITUENT / INDEX_CONSTITUENT
as_of_date            date
provider              CIVARCHAR(32)
quality               CIVARCHAR(32): OFFICIAL / ESTIMATED / PARTIAL / FALLBACK
coverage              numeric(12,6), nullable
metadata              text, JSON serialized from CompositionMetadata
created_at            timestamp
updated_at            timestamp
```

### `composition_constituent`

One constituent in a snapshot. Only fields used for joins, ordering, and weighting are columns.

```text
id                         Long PK
snapshot_resource_id       CIVARCHAR(64)
constituent_instrument_id  CIVARCHAR(64)
weight_percent             numeric(12,6), nullable
metadata                   text, JSON serialized from CompositionConstituentMetadata
created_at                 timestamp
updated_at                 timestamp
unique(snapshot_resource_id, constituent_instrument_id)
```

### `board_daily`

Materialized board metric for trend charts and ranking. It prevents recalculating historical board
series by traversing all constituents on every request.

```text
id                    Long PK
board_resource_id     CIVARCHAR(64)
date                  date
close_value           numeric(20,6)
currency              CIVARCHAR(8)
change_percent        numeric(12,6)
quality               CIVARCHAR(32): OFFICIAL / ESTIMATED
coverage              numeric(12,6), nullable
created_at            timestamp
updated_at            timestamp
unique(board_resource_id, date)
```

## Merge Strategy

Automatic merge is allowed only through configurable seed data plus exact normalization. The code
must not hard-code semantic guesses such as "Technology equals 科技". A seed can say that, and the
pipeline applies it automatically.

Unmatched provider boards are created as separate unified boards. Later seed updates may merge them.

## Implementation Plan

1. Add the new schema and persistence model.
2. Move existing fund composition writes and reads to composition snapshots.
3. Move board membership reads and writes to composition snapshots.
4. Keep fund valuation as a composition-derived read, not a separate `instrument_reference_value`
   table.
5. Keep board daily metrics, but mark official versus estimated quality explicitly.
6. Probe SWS, TDX, HKEX/Hang Seng, and US SEC/FMP/Finnhub coverage during provider implementation.

## Open Risks

- SWS and TDX stable official machine-readable access is not confirmed.
- HK classification source quality is not confirmed.
- Free FMP quota is too small for whole-market classification as a sole source.
- Full fund composition still depends primarily on EastMoney; Danjuan is top-constituents only and CNINFO
  PDF extraction remains a future offline pipeline.

## Completion Status

Archived on 2026-07-05.

Implemented:

- Unified board storage with self-owned `resource_id`, provider mappings, labels JSON, and no board
  region column.
- Generic composition snapshots and constituents for board members and fund portfolio constituents.
- Fund composition reads, collection, valuation, REST view, and frontend badges moved from the old
  `FundHolding` model to composition snapshots.
- Board membership reads and writes moved from `board_membership` to composition snapshots.
- Board daily metrics kept as materialized values with quality and coverage columns.
- `change.sql` now migrates old development data from `board`, `board_membership`, `board_daily`,
  and `fund_holding` into the new schema shape.

Validation:

- `cmd.exe /c gradlew.bat compileKotlin`
- `cmd.exe /c pnpm --dir frontend exec vue-tsc -b`

Residual notes:

- Historical identifiers such as `board_membership`, `fund_holding`, `disclosure_level`, and
  `stock_instrument_id` remain only in the migration SQL as source-column names.
- SWS, TDX, HKEX/Hang Seng, SEC/FMP, and CSI provider work remains future source expansion, not a
  blocker for this redesign.
