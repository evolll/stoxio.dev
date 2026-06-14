---
name: frontend-conventions
description: Frontend stack conventions - shadcn-vue, lightweight-charts, layout patterns
metadata:
  type: feedback
---

**UI framework:** shadcn-vue (style "new-york", baseColor neutral, lucide icons).
Build from `@/components/ui/*`; add more shadcn-vue components as needed.

**Stack:** Vue 3 `<script setup>` + TS strict, Tailwind v4, vue-i18n (en + zh-Hans), pinia,
vue-router, vue-sonner for toasts, lucide-vue-next icons, markdown-it for content rendering.

**Charts:** lightweight-charts (TradingView). `PriceChart.vue` handles area/candlestick/volume,
period/range/type selectors, theme sync. Interactive zoom/pan enabled in non-compact mode.

**Layout patterns:**
- App.vue: global `AppNavbar` (never per-page) + `<div class="min-h-0 flex-1"><RouterView /></div>`
- Pages use `h-full` not `h-screen` (App.vue owns the viewport height)
- AgentChatView: three-column (history | chat | portfolio sidebar)
- Floating Ask bar + Back button + Search overlay in App.vue

**Font sizes (enforced):**
- `text-xs`: ONLY for labels, badges, captions, timestamps
- `text-sm`: secondary content, form labels, descriptions
- `text-base`: primary body text, list item names, paragraph content
- `text-[10px]`/`text-[11px]`: only for uppercase tracking section labels
- Base html font-size: 16.5px

**Styling:**
- No Card overuse: prefer `rounded-lg border border-border/60` for list items
- `row-hover` class for consistent hover: `background-color: var(--accent)`
- No box shadows (Robinhood style: depth via borders)
- Tabular nums for financial data

**Instrument display:** show `code` + type Badge (split on first dot of canonical id).
Pass full canonical id to API calls.

**Money display:** `formatMoney()` accepts `number | Money` object. Money = `{ amount, currency }`.

**Chat bubbles:** user messages in right-aligned primary bubble. Assistant messages full-width,
no bubble, markdown rendered. Thinking/tool collapsible blocks between.

**Auto-scroll:** only auto-scroll to bottom when user hasn't manually scrolled up.
Reset on new message send or conversation load.
