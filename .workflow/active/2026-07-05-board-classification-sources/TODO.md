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

- [ ] Probe SWS / Shenwan industry classification sources.
  - Confirm whether official or stable machine-readable files are available.
  - Record source URL, update cadence, encoding, code system, hierarchy levels, and access terms.
  - Confirm whether the current useful taxonomy is Shenwan 2021 or another version.
- [ ] Design SWS provider names before implementation.
  - Candidate provider aliases: `sws-2021`, `sws-2021-level1`, `sws-2021-level2`, `sws-2021-level3`.
  - Keep provider names versioned if the upstream taxonomy version is visible.
- [ ] Implement SWS membership collection only after the probe.
  - Collector should produce source-native industry codes and names.
  - Mapping into unified boards must go through reviewed taxonomy aliases, not fuzzy name matching.
  - When a child industry is mapped, record the parent lineage as board memberships too.
- [ ] Add reviewed SWS aliases to the built-in hierarchical taxonomy.
  - Preserve hierarchy through `children` / `parent_resource_id`.
  - Prefer codes over Chinese names as aliases when both are available.
  - Do not add new tables or columns unless querying/filtering cannot work through `board_mapping`.
- [ ] Probe TDX / Tongdaxin industry and concept sources.
  - Confirm coverage, stability, access terms, and whether it can be used without desktop client files.
  - Decide provider names, for example `tdx-industry` and `tdx-concept`, only after the probe.
- [ ] Implement TDX as a supplemental collector if the probe passes.
  - TDX must not override SWS when both classify the same stock differently.
  - Concept classifications should remain concept boards, not industry boards.
- [ ] Add an explicit refresh/backfill path if existing stored board memberships prevent lazy refresh
  from picking up new SWS/TDX classifications.
- [ ] Update documentation after implementation.
  - Update `.agents/memory/data-source-reachability.md`.
  - Archive this workflow only after compile validation and source behavior are documented.

## Acceptance Criteria

- CN stocks can resolve reviewed unified industry classifications from SWS when SWS is available.
- Sina `sw*` compatibility remains a fallback and is not described as independent SWS coverage.
- TDX, if added, is clearly marked as supplemental and cannot silently become the canonical industry
  source.
- No index constituent implementation is introduced by this workflow.
- `cmd.exe /c gradlew.bat compileKotlin` passes after implementation.
