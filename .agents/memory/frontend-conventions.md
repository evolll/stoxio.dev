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
- Unified hover: `.row-hover` (clickable rows/nav/dropdown items → accent bg), `.hover-surface`
  (small controls: icon buttons, collapse headers, chips, pager arrows → accent bg + accent-foreground),
  `.cell-hover` (date-grid cells → neutral inset ring + brightness, avoids clashing with trend
  red/green backgrounds). Links keep `hover:underline`; Buttons keep variant hovers.
- No box shadows (Robinhood style: depth via borders)
- Tabular nums for financial data

**Date/time picking (no native inputs):** `DatePanel.vue` is the shared self-made 3-level date grid
(days/months/years drill, v-model:year/month/viewMode, slot-driven cell content via #day-cell etc.,
no native `<select>`/date input). `DateTimePicker.vue` (trade) = DatePanel + `TimeColumnSelect.vue`
(self-made hour/minute dropdown, inline non-teleported list so it doesn't trip the parent Popover's
outside-click). `GainLossCalendar.vue` uses DatePanel for its day heatmap; its week/month/year views
are custom aggregate layouts. Reuse these — do not reintroduce native date controls or shadcn
`ui/calendar`/`ui/native-select` (now unused).

**Instrument display:** show `code` + type Badge (split on first dot of canonical id).
Pass full canonical id to API calls.

**Money display:** `formatMoney()` accepts `number | Money` object. Money = `{ amount, currency }`.

**Chat bubbles:** user messages in right-aligned primary bubble. Assistant messages full-width,
no bubble, markdown rendered. Thinking/tool collapsible blocks between.

**Auto-scroll:** only auto-scroll to bottom when user hasn't manually scrolled up.
Reset on new message send or conversation load.
