# Dynamic AI Model Profiles

> Status: completed
> Date: 2026-07-12

## Goal

Replace the fixed `AiModelTier` enum with operator-managed model profiles. A profile is a user-selectable execution option with a stable `resourceId`, localized labels, connection information, execution configuration, and pricing.

## Confirmed Decisions

- A profile is one configured model option. There is no separate tier entity and no `slug` or `displayName`.
- User-visible labels are required for `zh-Hans` and `en`. The admin UI selects the locale from a supported-locale dropdown instead of accepting a free-form locale key.
- `order` is server-owned. The admin UI reorders the complete profile list through drag and drop; individual profile edits cannot set it.
- A single enabled default profile is required. New profiles are disabled by default.
- Profiles are never physically deleted. Disabling removes a profile from new user selections but preserves historical references.
- Connection settings remain flexible: `provider` stays an operator-entered string.
- `reasoningEffort` is an optional value inside execution configuration. When absent, the backend omits `reasoning_effort`, which means provider default behavior rather than an asserted no-reasoning mode.
- Gemini native protocol is out of scope. This iteration supports OpenAI-compatible endpoints.
- Users can choose a profile per turn. A conversation's current selection is derived from the latest assistant message on the active branch that has `modelResourceId` metadata.
- A disabled profile referenced by a historical conversation is shown as unavailable. The user must explicitly choose an enabled profile before sending; no silent fallback occurs.
- Conversation compaction and title generation use the profile that triggered the turn. A scheduled agent task uses its saved profile; a task without one uses the current default. A disabled explicitly referenced profile fails the task.
- Model changes are effective on the next request without a service restart.

## Persistence

`ai_model` keeps only queryable and identity state:

```text
id
resource_id
order
is_default
enabled
labels
connection
execution
pricing
created_at
updated_at
```

- `order`, `is_default`, and `enabled` are scalar state used by catalog queries.
- `labels`, `connection`, `execution`, and `pricing` are typed objects serialized as JSON text through dedicated ObjectMapper-backed JPA converters.
- `labels` contains localized user-visible labels.
- `connection` contains provider, base URL, API key, and model name.
- `execution` contains context window and optional reasoning effort.
- `pricing` contains input and output credit rates per 1,000 tokens.

`ChatMessageMetadata` stores `modelResourceId` for every assistant message as soon as the message row is created. It remains the source of truth for a conversation's latest active model.

## API and UI

- Admin catalog supports list, create, update, enable/disable, choose default, and complete-list reorder operations addressed by `resourceId`.
- Public catalog returns enabled profiles with `resourceId`, labels, context window, and default state. Connection and pricing details remain admin-only.
- The chat selector uses profile IDs rather than enum names. It applies the selected conversation's derived model before context usage is refreshed.
- The models admin page uses reusable profile editing and list surfaces. The locale selector exposes only supported locales.

## Migration

- Update `server/src/main/resources/db/baseline/baseline.yaml` to the final schema for new installs.
- Add a manual PostgreSQL migration to `server/src/main/resources/db/changelog/0.1.0/change.sql`. It is deliberately not registered as an incremental Liquibase changeset.
- Preserve existing model `resourceId` values. Map FREE, STANDARD, and PRO rows to compact order, labels, default, connection, execution, and pricing values.
- Rewrite scheduled task action JSON from `tier` to `modelResourceId`.
- Existing assistant metadata without a model ID falls back visibly to the catalog default. Existing headless tier metadata is mapped where possible.

## Verification

- LangChain4j 1.16.2 OpenAI chat and streaming builders both expose `reasoningEffort(String)`. The dynamic delegates set it only when the execution value is non-blank; `returnThinking` and `sendThinking` remain content handling behavior rather than an enablement toggle.
- `cmd.exe /c gradlew.bat :agent:agent-service:compileKotlin :server:compileKotlin` passed.
- `cmd.exe /c gradlew.bat :agent:agent-service:test` passed.
- `cmd.exe /c pnpm build` passed in `frontend/`.
- Vite is available at `http://127.0.0.1:6800/` for manual UI inspection.
- PostgreSQL migration was statically reviewed. The local WSL environment has neither Docker integration nor PostgreSQL client binaries, so `change.sql` was not executed here.
