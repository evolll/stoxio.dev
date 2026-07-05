# Board Classification Source Expansion TODO

> Created: 2026-07-05
>
> Scope: CN board classification source expansion after the board redesign. This workflow is only for
> board classification sources. Index constituents are explicitly out of scope for this round.

## Current State

- The board model now stores unified boards in `board`, provider aliases in `board_mapping`, and
  memberships through the generic composition model.
- The built-in taxonomy is local and hierarchical. It seeds canonical boards and reviewed aliases.
- Sina board nodes are connected as a low-priority fallback. Sina `sw*` nodes may carry Shenwan-like
  industry nodes, but they are still Sina-provided data and are not an independent SWS provider.
- SEC SIC is connected for US classification when `market.source.sec.user-agent` is configured.
- SWS 2021 first-level industry classification is connected through the official SWS Research
  component endpoint. Only reviewed `sws-2021-level1` aliases are mapped into the unified taxonomy.

## Source Roles

- SWS / Shenwan: preferred CN industry backbone after a source probe confirms stable machine-readable
  access, coverage, and acceptable terms.
- TDX / Tongdaxin: CN industry and concept supplement only. Do not treat it as canonical before the
  same probe is complete.
- Sina: low-priority fallback and compatibility layer. Keep Sina aliases separate from SWS and TDX
  aliases.
- EastMoney BK: auxiliary source for native board memberships. Do not fuzzy-merge it into the canonical
  taxonomy without reviewed aliases.

## TODO

- [x] Probe SWS / Shenwan industry classification sources.
  - Confirm whether official or stable machine-readable files are available.
  - Record source URL, update cadence, encoding, code system, hierarchy levels, and access terms.
  - Confirm whether the current useful taxonomy is Shenwan 2021 or another version.
- [x] Design SWS provider names before implementation.
  - Candidate provider aliases: `sws-2021`, `sws-2021-level1`, `sws-2021-level2`, `sws-2021-level3`.
  - Keep provider names versioned if the upstream taxonomy version is visible.
- [x] Implement SWS membership collection only after the probe.
  - Collector should produce source-native industry codes and names.
  - Mapping into unified boards must go through reviewed taxonomy aliases, not fuzzy name matching.
  - When a child industry is mapped, record the parent lineage as board memberships too.
- [x] Add reviewed SWS aliases to the built-in hierarchical taxonomy.
  - Preserve hierarchy through `children` / `parent_resource_id`.
  - Prefer codes over Chinese names as aliases when both are available.
  - Do not add new tables or columns unless querying/filtering cannot work through `board_mapping`.
- [x] Probe TDX / Tongdaxin industry and concept sources.
  - Confirm coverage, stability, access terms, and whether it can be used without desktop client files.
  - Decide provider names, for example `tdx-industry` and `tdx-concept`, only after the probe.
- [x] Implement TDX as a supplemental collector if the probe passes.
  - TDX must not override SWS when both classify the same stock differently.
  - Concept classifications should remain concept boards, not industry boards.
- [x] Add an explicit refresh/backfill path if existing stored board memberships prevent lazy refresh
  from picking up new SWS/TDX classifications.
- [x] Update documentation after implementation.
  - Update `.agents/memory/data-source-reachability.md`.
  - Archive this workflow only after compile validation and source behavior are documented.

## Probe Results

- SWS official source: `https://www.swsresearch.com/institute-sw/api/index_publish/details/component_stocks/`
  with query parameters `swindexcode`, `page`, and `page_size`. It returns JSON component rows for
  SWS Research published indices. The implemented collector queries reviewed Shenwan 2021 first-level
  industry index codes and builds an in-memory stock-to-industry index with a 24-hour TTL.
- SWS official static file: `https://www.swsresearch.com/swindex/pdf/SwClass2021/StockClassifyUse_stock.xls`
  is also available as a 2021 stock classification spreadsheet. It was not used in production code
  because the JSON endpoint avoids adding an Excel parser dependency.
- SWS provider names in code: `stoxio-sector-sws` is the internal unified-board provider, while
  reviewed source aliases use `sws-2021-level1`.
- TDX probe result: no stable official or clearly licensed machine-readable HTTP source was confirmed
  that works without desktop client data files. No TDX collector was added. Future TDX work should use
  separate provider names such as `tdx-industry` and `tdx-concept` only after a source passes this probe.
- Backfill path: existing stored board memberships can be refreshed explicitly through
  `PUT /api/v1/admin/collection/instruments/{instrumentId}/boards`.

## Acceptance Criteria

- CN stocks can resolve reviewed unified industry classifications from SWS when SWS is available.
- Sina `sw*` compatibility remains a fallback and is not described as independent SWS coverage.
- TDX, if added, is clearly marked as supplemental and cannot silently become the canonical industry
  source.
- No index constituent implementation is introduced by this workflow.
- `cmd.exe /c gradlew.bat compileKotlin` passes after implementation.
