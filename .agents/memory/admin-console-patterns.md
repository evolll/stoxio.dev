---
name: admin-console-patterns
description: Admin backoffice patterns — lampray-style user drill-in, config grouping, data browsing, provider layer
metadata:
  type: project
---

# Admin Console Patterns

## User detail drill-in (lampray style)

Route: admin users list → click user row → `UserDetailView` → click related-data entry → list page.

- `UsersView` rows are clickable (`cursor-pointer`, `@click` navigates to `admin-user-detail/:userId`).
- `UserDetailView` shows: user profile header + token usage grid + related-data entries (each with count, clickable).
- Action selects inside user rows use `@click.stop` to avoid triggering navigation.

## Config page (grouped, foldable with search)

- `ConfigView.vue` groups config keys by their first dotted segment (e.g. `agent.*`, `database.*`).
- Each group is a collapsible section with a ChevronDown toggle.
- Top search bar filters by key or description.
- **Single-item save**: each row has its own Save button, saves via `PUT /admin/config/{key}` and calls `refreshItem()` for partial refresh.
- **Group save**: section header shows unsaved count badge + Save Group button.
- **Save all**: top-right button saves every changed item.
- Secret fields show "Set"/"Not set" indicator, placeholder input, never echo values back.

## Data browsing (market collection)

- `DataView.vue` — single page with 4 tabs (Instruments / Quotes / News / Macro).
- Each tab loads paged data from `GET /admin/data/{resource}?page&size`.
- Uses border-row layout (`rounded-lg border border-border/60`), no Card.
- Repositories (`InstrumentRepository`, `QuoteRepository`, `MarketNewsRepository`, `MacroDataRepository`) gained `findAllPaged(PageRequest)` methods.

## Conversations browser

- `ConversationsView.vue` — paged list of all conversations (newest first), click to drill into messages.
- `ConversationMessagesView.vue` — readonly transcript showing role badge + content text + token usage per message.
- Backed by `AdminConversationController` using `AgentAdminQuery.listAllConversations` + `ConversationHistory.listMessages`.

## Provider layer discipline

**Do NOT** create a server-side "aggregation service" that injects repositories from multiple modules.
**DO** add admin query methods to each module's own api/service layer, returning domain models (not entities).

Module contract pattern:
```
Module api:     interface XxxProvider {  fun adminQuery(...): DomainModel }
Module service: class XxxProviderImpl(private val repo: XxxRepository) : XxxProvider
Server:         class AdminController(private val xxxProvider: XxxProvider) { ...map to View }
```

Established providers for admin queries:
| Module | Provider | Method |
|--------|----------|--------|
| agent | `AgentAdminQuery` | `listAllConversations`, `aggregateTokenUsage`, `userAgentStats` |
| agent | `UserMemoryProvider` | `listForUser(userId)` |
| portfolio | `HoldingProvider` | `listHoldings(userId)` |
| portfolio | `TransactionProvider` | `listTransactions(userId)` |
| portfolio | `PortfolioWatchlistProvider` | `list(userId)` |
| user | `UserPreferenceProvider` | `getAll(userId)` |
| security | `InvitationCodeProvider` | `countUsagesByUser(userId)` |

**Why:** Cross-module repository injection in server creates a God Service that leaks entities and breaks module boundaries. Returning domain models from each module keeps server skinny and modules independently testable.
