# Service Layer Nullable Cleanup

> 2026-06-25. Systematically audit nullable return types and fields across service/api/repository layers, identify candidates that can be tightened to non-null (either the value is always present, or "not found" should throw instead of returning null).
>
> Participants: user

## Principles

- **"不存在就抛异常" is valid**: Making a method non-null doesn't mean it must always have a value — it means "caller should not need to handle absence as normal flow". Throw `NoSuchElementException` (or domain-specific) when the data is expected to exist.
- **null is valid when**: absence is a normal business state (e.g. unread = null, root message has no parent, quote OHLC may be missing for indices).
- **Chain elimination**: The goal is to reduce multi-level `?.` chains. A single null at the root is fine; 3+ levels of `?.` is the target.

## P0: Implementation already guarantees non-null

| Location | Current | Target | Reason |
|----------|---------|--------|--------|
| `MarketQuery.instrumentName(id)` | `String?` | `String` | Impl falls back to `id.code`, never returns null |
| `MarketQueryImpl.instrumentName(id)` | `String?` | `String` | Same — impl change only, API must follow |
| `HoldingProviderImpl.nativeCurrencyOf(id)` | `String?` | `String` | Elvis to `DEFAULT_CURRENCY`, effectively non-null |
| `HoldingProviderImpl.resolveFxRate(from, to, date)` | `BigDecimal?` | `BigDecimal` | Elvis to `BigDecimal.ONE`, effectively non-null |
| `ChatMessageMetadata.model` | `String?` | `String` | Every AI call records model |
| `ChatMessageMetadata.inputTokens` | `Int?` | `Int` | Every AI call counts tokens |
| `ChatMessageMetadata.outputTokens` | `Int?` | `Int` | Same |
| `ChatMessageMetadata.totalTokens` | `Int?` | `Int` | Same |
| `FundHolding.name` | `String?` | `String` | Disclosure always has name |

## P1: "Not found" should throw

| Location | Current | Target | Reason |
|----------|---------|--------|--------|
| `MarketQuery.findInstrument(id)` | `Instrument?` | `Instrument` | Callers expect instrument to exist on lookup |
| `ScheduledTaskService.get(userId, taskId)` | `ScheduledTaskView?` | `ScheduledTaskView` | User's own task should exist |
| `ScheduledTaskService.setEnabled(userId, taskId, enabled)` | `ScheduledTaskView?` | `ScheduledTaskView` | Same |
| `MarketNewsQuery.findById(id)` | `MarketNews?` | `MarketNews` | Fetched by known ID, should exist |
| `FundQuery.valuation(id)` | `FundValuation?` | `FundValuation` | Valuation requested for known instrument |
| `MacroQuery.latestValue(region, indicator)` | `MacroDataPoint?` | `MacroDataPoint` | Region+indicator should have data |
| `ScheduledTaskServiceImpl.get(userId, taskId)` | `ScheduledTaskView?` | `ScheduledTaskView` | Impl must follow API |
| `ScheduledTaskServiceImpl.setEnabled(...)` | `ScheduledTaskView?` | `ScheduledTaskView` | Same |
| `MarketQueryImpl.findInstrument(id)` | `Instrument?` | `Instrument` | Impl must follow API |
| `MarketNewsQueryImpl.findById(id)` | `MarketNews?` | `MarketNews` | Impl must follow API |
| `MacroQueryImpl.latestValue(region, indicator)` | `MacroDataPoint?` | `MacroDataPoint` | Impl must follow API |
| `FundQueryImpl.valuation(id)` | `FundValuation?` | `FundValuation` | Impl must follow API |

## P2: Need per-call-site audit before changing

| Location | Current | Tentative | Risk |
|----------|---------|-----------|------|
| `MarketQuery.latestQuote(id)` | `Quote?` | `Quote` or keep | Many callers (watchlist, portfolio, fund) tolerate no-quote. Must check each |
| `ExchangeRateProvider.latestRate(from, to)` | ✅ `BigDecimal` | Done | Missing rates throw market data errors; partial conversion catches locally |
| `ExchangeRateProvider.rateOnDate(from, to, date)` | ✅ `BigDecimal` | Done | Same |
| `AiModelProvider.listForTier(tier)` | `AiModelInfo?` | `AiModelInfo` or keep | Tier may have no model configured |
| `AiModelProvider.resolve(tier)` | `ModelConnection?` | `ModelConnection` or keep | Same |
| `ConversationUserResolver.resolveUserId(conversationId)` | `Long?` | `Long` or keep | Conversation may be deleted |
| `MarketQuery.resolveInstrument(query)` | `InstrumentId?` | likely keep | Free-text parse failure is normal |

## P3: Low priority / cosmetic

| Location | Current | Target | Reason |
|----------|---------|--------|--------|
| `Quote.volume` | `Long?` | `Long` (0 default) | All major markets (A/HK/US) always have volume |
| `LoginRegisterService.getLoginStrategy(type)` | `@NonNull` returns null | throw `IAE` | Broken contract, Map.get() can miss |
| `SystemConfigRepository.upsert(key, value)` | `value: String?` | non-null + null=delete | Downstream risk |

## Scope excluded (keep nullable)

- **All Repository `findBy*` methods** (27 methods): "DB not found = null" is standard Kotlin JPA idiom. Changing to throw is over-engineering for query methods.
- **`Quote.open/high/low`**: Indices, currencies, funds genuinely have no OHLC.
- **`FundHolding.lastPrice/changePercent`**: Filled on read, quote may be unavailable.
- **`FundValuation.selfEstimate/selfEstimatePercent`**: Cannot compute without holdings/quotes.
- **`ChatMessage.parentId/activeChildId`**: Tree structure needs null for root/leaf.
- **`UserNotification.readAt`**: Semantically null-while-unread.
- **`TaskSchedulerService.armed/armedAt`**: Not-yet-armed is a state, not an error.
- **`Announcement.expiresAt`**: Never-expiring announcements.

## Execution order

1. **P0** (8 items): Tighten to non-null, no behavioral change
2. **P1** (12 items): Change "return null" to "throw", update callers
3. **P2** (7 items): Audit each call site, decide per-method
4. **P3** (3 items): Bonus cleanup

## Naming update

- Do not introduce `*OrNull` names for service-layer public APIs.
- Use non-null methods plus domain exceptions when callers require data.
- Use role words such as `find*` when absence is a normal lookup result.
