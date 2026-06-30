# Chat Directives & user_ask (interactive feedback)

Added 2026-06-20. Two capability families on top of the existing chat: richer display directives, and
a model-driven question tool (`user_ask`, legacy stored name: `askUser`).

## Display directives: two families + a markdown path

The assistant embeds widgets via ` ```directive ` fenced JSON blocks (parsed in
`frontend/src/lib/directives.ts`, rendered in `DirectiveRenderer.vue`). Decide where a capability
goes by this rule:

- **By-reference directive** (existing: `chart`, `instrument`, `portfolio`, `calendar`, `compare`):
  carries only an id (e.g. `instrumentId`); the widget fetches its own data. For first-class financial
  views with backend endpoints.
- **By-value directive** (`timeline`, `steps`, `diagram`): carries its data inline; the model
  transcribes it from tool results into the JSON. Generic, **not bound to any instrument** (timeline
  uses an optional generic `link`, NOT an `instrumentId`). For mid-size data (tens of points) with no
  backend endpoint. Does not violate "every figure from a tool" - the number still came from a tool,
  the model only transcribes it.
- **Markdown, not a directive**, when the thing is fundamentally prose. A callout (highlighted
  conclusion/risk) is a GitHub-flavored alert blockquote (`> [!WARNING] ...`), implemented as a
  markdown-it rule in `frontend/src/lib/markdown.ts` (same pattern as the existing `table_open`/
  `link_open` rules), styled via `.md-callout*` in `index.css`. Reasons: it keeps inner markdown,
  streams line-by-line (no fence-close wait), and is the syntax the model already knows. Tables stay
  markdown too. Rule of thumb: rich-text -> markdown; structured data component -> directive.

Frontend wiring for a new by-value directive: extend `ChatDirective` union in
`lib/types/advisor.ts`, add a `*Card.vue` under `components/chat/`, add a branch in
`DirectiveRenderer.vue` (use `asArray<T>` for object arrays). The prompt's `<directives>` section
documents each type for the model.

`diagram` is frontend-rendered SVG, not Mermaid. It uses `DiagramCard.vue` plus
`lib/controlledDiagram.ts`. The model outputs only `{type,title?,nodes,edges}` where nodes are
`{id,label,detail?,tag?}` and edges are `{from,to,label?}`. Allowed tags are UI intents only:
`primary`, `secondary`, `info`, `success`, `warning`, `danger`; unknown tags fall back to
`secondary`. The model must not output colors, CSS, `classDef`, icons, shapes, theme variables, or
layout styling. Frontend owns colors, badge-like tag labels, node styling, layout, and rounded elbow
SVG paths. `diagram` has no backend interaction and is not captured by directive snapshots.

## user_ask: model-driven, non-blocking, cross-turn resume

The model asks the user a structured multiple-choice question via the `user_ask` `@Tool`. This is the
Claude Code "human-as-tool" pattern adapted to a no-persistent-process web backend (equivalent to its
`defer` path): pause -> persist -> resume from history.

Key decisions (each one was a deliberate correction during design):

- **Engineering interrupt, not model self-restraint.** langchain4j 1.16.2 `DefaultToolExecutor`
  defaults `propagateToolExecutionExceptions=false`, so an exception thrown *inside* a `@Tool` body is
  swallowed into a tool result and fed back to the model. So `AskUserTool.ask`'s body never runs;
  the call is intercepted in `AdvisoryService`'s `beforeToolExecution` (the same proven checkpoint as
  `GenerationCancelledException`), which emits the question and throws `AskUserInterruptException` to
  unwind the tool loop. The model is cut off before it can continue - deterministic, not "please stop".

- **Strong-typed tool params** so the model never hand-writes JSON: `inputType: AskInputType` (enum)
  and `options: List<AskOption>`. POJO field descriptions MUST use `@field:Description` (langchain4j
  reads declared fields via `getDeclaredFields`, not the Kotlin getter); `@P` is parameter-only.

- **LLM tool-pairing contract + append-only, reconciled.** Every `tool_call` must be answered by a
  `tool_result` before the next message. The asking turn persists ACTIVE with a trailing
  `tool_call(user_ask)` and NO result (written once, never modified). `DatabaseChatMemoryStore`'s
  `expandAssistantBlocks` synthesizes a placeholder `tool_result` for the dangling user_ask call when
  rebuilding the window, so the API sees a valid pair. Note: `tool_call -> tool_result -> user_message`
  is legal; only a dangling `tool_call -> user_message` is not.

- **Resume reuses `advise()`, not low-level chat.** langchain4j declarative `advise(@UserMessage ...)`
  *requires* and always appends a UserMessage. So the answer is fed as the continuation turn's user
  message (the selected labels joined), via `POST /advisor/conversations/{id}/answer`. It lands right
  after the asking turn on the active path, so `expandAll` rebuilds
  `AiMessage(user_ask) -> synthetic tool_result -> UserMessage(answer) -> continuation`. No row is ever
  rewritten. "Awaiting answer" is a derived state (active-path tail is an unanswered user_ask tool_call),
  not a stored flag.

- **No-block, survives long waits.** The interrupt frees the thread; resume state lives entirely in DB
  history. The user can close the page and answer hours later. The `langchain4j-agentic` module's
  `HumanInTheLoop` was rejected: it is orchestrator-driven (a fixed workflow step), not model-driven,
  and would need a full rewrite off `AiServices`.

### Files

Backend: `AskUserTool` / `AskInputType` / `AskOption` (agent tools), `AskUserInterruptException`
(agent service), `AdvisoryService` (intercept + persist + `onAsk`), `DatabaseChatMemoryStore`
(synthetic pairing), `ChatStreamEvent.Ask` + `GenerationSession.estimateSize` + `AnswerRequest` +
`AdvisorController.answer`/`streamInto` (server). Prompt: `<asking>` section in `AdvisorSystemPrompt`.

Frontend: `AskForm.vue` (single/multi, read-only when answered), `AgentChatView` (`AskMessage` in the
`ResponseMessage` union; `groupResponse` flushes it as its own segment so it is NOT folded into the
process group like a tool chip; `mapAssistantBlocks` parses `toolName==='user_ask'` and legacy
`toolName==='askUser'`; `submitAnswer`
calls `advisorApi.answer`), `advisor.service.ts` (`ask` SSE case + `answer` method). Disconnect/refresh
resume is free: the `ask` event is buffered with a seq in `GenerationSession`, replayed by the existing
`resumeStream`.
