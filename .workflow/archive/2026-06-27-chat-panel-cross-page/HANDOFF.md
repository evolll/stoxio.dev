# ChatPanel — Cross-page Agent Chat

> 2026-06-27. Make the Agent chat available on every page, not just `/agent`.
>
> **Decision:** ChatPanel on the **left** side (16rem), history slides out from within the panel, covering the chat area. Homepage stays as-is (three-column layout).

---

## Layout design

### Homepage (`/agent`) — no change

```
┌─── History ───┬────── Chat (flex-1) ──────┬── Portfolio ──┐
```

### Other pages (instrument, portfolio, news, settings, etc.)

```
┌── ChatPanel (16rem) ─┬─── Page content (flex-1) ──────┐
│  ☰  current chat...  │                                │
│                      │   instrument / portfolio /     │
│  [input box]         │   news / settings etc.         │
│                      │                                │
└──────────────────────┴────────────────────────────────┘

Click ☰ →
┌── ChatPanel ──────────┤
│ Conversation list     │  (page content unchanged)
│ slides out,           │
│ covers chat area      │
│                       │
│ Click ☰ again to      │
│ collapse back         │
└───────────────────────┘
```

### Admin pages — excluded (ChatPanel not shown)

---

## Architecture

### State sharing

`AgentChatView` (homepage) and `ChatPanel` (other pages) must share the same conversation state — `turns`, `input`, `editingTurn`, `showHistory`, `userScrolledUp`, streaming callbacks, etc.

**Approach:** Extract all local state + logic from `AgentChatView.vue` into a **module-level singleton composable** `useChatPanel.ts`. Both components import from the same composable instance.

```
useChatPanel.ts (module-level refs)
    ↙                ↘
ChatPanel.vue     AgentChatView.vue
(other pages)     (homepage, three-column layout)
```

### Current state ownership

| State | Currently in | Target |
|-------|-------------|--------|
| `turns`, `input`, `editingTurn`, `showHistory`, `userScrolledUp`, `scrollEl`, `historyRef`, `abortController`, `stopping`, `directiveSnapshots`, `lastConversation` | `AgentChatView.vue` (local refs) | `useChatPanel.ts` |
| `conversationId`, `sending`, `tier`, `generatingIds`, `contextTokens`, `pendingQuestion` | `useChatStore` (Pinia) | **stay** (already global) |

---

## File changes

### New

| File | Content | Est. lines |
|------|---------|------------|
| `composables/useChatPanel.ts` | Singleton composable: `turns`, `input`, `showHistory`, `editingTurn`, `userScrolledUp`, `scrollEl`, `historyRef`, `lastConversation`, `directiveSnapshots` + all functions (`send`, `stopGeneration`, `selectConversation`, `switchVersion`, `startEdit`/`confirmEdit`/`cancelEdit`, `scrollToBottom`, `resumeActiveStream`, `refreshDirectiveSnapshots`, `refreshContextUsage`, `streamCallbacks`, `runGeneration`, `submitAnswer`, `detachStream`, `rollbackLastTurn`, `reloadTree`, `scheduleContextUsageRefresh`, `scheduleTitleRefresh`, `mapHistoryToTurns` + helpers) | ~380 |
| `components/chat/ChatPanel.vue` | Left-side panel (16rem): narrow chat view with history slide-over overlay. Reuses `ConversationList`, `ChatMessageBubble`, `EmptyState`, `AskForm`, `DirectiveRenderer`, `AgentProcessGroup` | ~120 |

### Modified

| File | Change | Est. |
|------|--------|------|
| `views/AgentChatView.vue` | Strip all extracted state/logic, import `ChatPanel`, keep as three-column layout shell (left `ConversationList` from sidebar + center `ChatPanel` + right `PortfolioSidebar`) | ~900 removed |
| `App.vue` | Add `ChatPanel` alongside `RouterView` for non-agent routes. Adjust `KeepAlive` — ChatPanel no longer needs KeepAlive (state is composable singleton) | +30 |

### No changes

| File | Reason |
|------|--------|
| `stores/chat.ts` | Already holds global state, no change needed |
| `router/index.ts` | Routing stays the same; ChatPanel is rendered by App.vue, not a route |
| All `components/chat/*.vue` | Reused as-is |
| `advisor.service.ts` | Same API, same call pattern |
| Admin views | Not affected |

---

## Implementation steps

1. **Create `composables/useChatPanel.ts`** — extract ~380 lines of state + functions from `AgentChatView.vue`. All refs become module-level. Export `provideChatPanel()` / `injectChatPanel()` or direct singleton exports for scrollEl ref bridging.

2. **Create `components/chat/ChatPanel.vue`** — left-aligned panel with:
   - Fixed width `w-64` (16rem), full height
   - History toggle (☰ button) that slides `ConversationList` over the chat area as an absolute overlay
   - Center area renders chat messages or `EmptyState`
   - Bottom: input box (reuse `AskForm` or inline)
   - `/` triggers same sizing as homepage chat

3. **Refactor `AgentChatView.vue`** — reduce to layout shell:
   - Left: `SidebarModeSwitch` + `ConversationList` (same as current)
   - Center: `<ChatPanel />`
   - Right: `<PortfolioSidebar />`
   - The `showHistory` ref for the left sidebar stays **separate** from `ChatPanel`'s internal `showHistory` (two different collapse states: homepage sidebar vs panel's internal history overlay)

4. **Modify `App.vue`**:
   - After `RouterView`, conditionally render `<ChatPanel />` when route is not `/agent` and not admin
   - Remove `AgentChatView` from `KeepAlive` include list (ChatPanel stays rendered, not cached)
   - ChatPanel's composable singleton ensures state survives route changes

---

## Key considerations

- **Two `showHistory` states coexist**: Homepage has the left sidebar collapse (`ConversationList` on the left of `AgentChatView`), while `ChatPanel` has its own internal history slide-over. These are independent refs.
- **`scrollEl` DOM bridging**: The composable needs a `scrollEl` ref that `ChatPanel.vue` binds to. Use a return value from the composable that the template binds via `:ref`.
- **Lifecycle hooks**: `onMounted` in the composable should handle `bindGeneratingStatus` + `consumeAndSend` + `resumeActiveStreamIfAny`. `onActivated` is only needed for homepage (KeepAlive) — other pages mount fresh.
- **`watch(() => chat.pendingQuestion)`**: Must live in the composable so both `ChatPanel` and `AgentChatView` respond to global Ask bar submissions.
- **16rem width**: Start here; user can adjust after seeing it in practice.

---

## TODO

- [x] Create `composables/useChatPanel.ts`
- [x] Create `components/chat/ChatPanel.vue`
- [x] Refactor `views/AgentChatView.vue` (consume ChatPanel)
- [x] Modify `App.vue` (conditionally render ChatPanel)
- [x] Run `pnpm dev` and verify:
  - Homepage three-column unchanged
  - Other pages show left ChatPanel + page content
  - History slide-over in ChatPanel works
  - Conversation state shared between homepage and other pages
  - Global Ask bar works from any page
- [x] Archive this workflow on completion
