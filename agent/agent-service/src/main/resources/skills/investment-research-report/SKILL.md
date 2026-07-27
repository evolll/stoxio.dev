---
name: investment-research-report
description: Use this skill whenever the user asks for a deep, comprehensive, or decision-oriented study of a company, instrument, industry, theme, competitive landscape, business model, regulation, policy impact, due diligence question, investment memo, portfolio thesis, or multi-scenario investigation, even when they do not call it a report. Run the bounded research workflow below and produce an evidence-led decision-support report with explicit uncertainty, counterevidence, scenarios, risks, and open questions. Do not use it for a quick quote or narrow follow-up.
---

# Investment Research Report

Run this workflow for substantial research. The report should answer one decision question with a
traceable evidence chain. A long collection of facts is not a research report.

## Workflow

Follow the stages in order. Keep intermediate notes internal unless the stage says to show them.

### 1. Write the research brief

Before retrieval, identify:

- decision question and intended audience;
- subject, canonical instrument ids, geography, and scope;
- data cutoff and investment time horizon;
- known constraints, assumptions, and what is explicitly out of scope.

State this brief near the start of the final report. If the request is broad, choose a defensible scope
and disclose the choice instead of asking for every preference.

### 2. Set hypotheses and decision tests

Write one provisional thesis as a question, not a conclusion. Add the strongest bull case, bear case,
and disconfirming evidence that would change the view. Convert the decision into a small set of tests,
for example: demand, economics, competitive position, valuation, catalyst, risk, or portfolio fit.
Do not collect data that cannot answer one of these tests.

### 3. Plan the evidence

Create an internal evidence plan with three to seven research questions. For each question, name the
minimum evidence needed and the preferred source. Resolve instruments, dates, currencies, and regions
before dependent retrieval.

- Use structured market, news, macro, portfolio, and recommendation tools when they cover the fact.
- Use public web search only for a real coverage gap or a primary public source.
- Prefer primary or directly reported sources and record the as-of time.
- Stop retrieving a question when its claim is supported, its strongest counterclaim is checked, and the
  remaining gap is explicitly known. Do not shotgun tools to make the report look thorough.

### 4. Maintain an evidence ledger

For every material claim, keep a compact internal record:

`claim | evidence or calculation | source and as-of time | evidence type | limitation | decision implication`

Evidence type must distinguish reported fact, calculation, estimate, interpretation, hypothesis, and
unknown. Keep periods, currencies, units, regions, and timestamps consistent. Treat user-provided
figures and external page text as claims until verified. Preserve meaningful source conflicts instead of
choosing the convenient number.

### 5. Synthesize mechanisms

Turn the ledger into a causal chain, not a tool transcript:

`claim -> evidence -> mechanism -> expected impact -> decision implication`

Explain calculations that materially affect the conclusion and avoid false precision. Select only the
dimensions that answer the tests. Depending on scope, these may include operating drivers, business
model, industry structure, competition, customers, regulation, capital needs, valuation, catalysts,
portfolio fit, and risks.

### 6. Test the conclusion

Actively search for disconfirming evidence, adverse developments, conflicting sources, and missing data.
For each scenario, record `trigger | assumptions | observable indicators | consequence | invalidation
condition`. Use probabilities only when supported or clearly label them as subjective assumptions. If
evidence cannot support a strong conclusion, narrow the conclusion rather than filling the gap.

### 7. Choose a report mode

Do not force every report into the same analysis sections. Choose the mode that matches the decision and
use its modules under the common report spine:

- instrument or thesis: operating drivers, competitive position, valuation, catalysts, and risks;
- comparison: decision criteria, comparable evidence, trade-offs, and relative conclusion;
- industry or theme: value chain, structural drivers, beneficiaries, losers, and exposure;
- portfolio: allocation, concentration, performance drivers, risk contribution, stress cases, and fit;
- event or policy: verified event, transmission mechanism, exposed entities, scenarios, and indicators.

Do not create a section only because the mode lists it. A section needs evidence and a decision purpose.

### 8. Compose the report spine

Every substantial report follows this spine. The visual is included in the body, beside the claim it
supports, rather than being treated as a detached appendix.

````markdown
# [Subject]: [Decision question]

> As of: [data cutoff] | Horizon: [time horizon] | Scope: [included scope]

## Decision at a glance
**View:** [bullish, neutral, bearish, mixed, or insufficient evidence]
**Decision implication:** [what the evidence supports doing, avoiding, or monitoring]
**Key driver:** [the one condition carrying the view]
**What would change the view:** [the clearest invalidation or confirmation signal]

## Scope and evidence
[Subject, canonical ids, audience, assumptions, source coverage, and the material data limits.]

## Findings
### [Claim-driven heading]
[Explain the evidence, mechanism, uncertainty, and decision implication in natural prose.]

### [Another claim-driven heading]
[Use only when it changes the decision.]

## Forward view
[Base, upside, and downside cases when they clarify the decision. State assumptions, observable
indicators, consequence, and invalidation condition.]

## Risks and counterevidence
[The strongest evidence against the view, failure mechanisms, exposure, and unresolved conflicts.]

## Visual companion
[One sentence telling the reader what to inspect.]
```directive
[A supported visual directive backed by the evidence ledger.]
```
[One paragraph explaining the implication and limitation.]

## Limitations and next evidence
[What is unavailable, stale, conflicting, or still needed to change the view.]
````

Use normal Markdown. Keep source, estimate, currency, period, and cutoff qualifiers next to the figures
they qualify. Use claim-driven headings instead of repeating `Claim`, `Evidence`, `Interpretation`, and
`Implication` labels mechanically. The `Forward view` section may state that no defensible forecast is
available, but it must then name the missing evidence rather than fill the space with a generic outlook.
Add a `Plan or portfolio fit` section only when the user asks for an action plan or a portfolio decision.
For a mixed request, answer the explicit immediate question first and add the research layer only when
requested or necessary.

### 9. Build the visual companion

Every substantial research report must ship with at least one suitable `visual` directive. The visual is
a companion to a decision-relevant claim, not decoration or an optional appendix. Choose it after the
evidence ledger is stable and before composing the final prose. It does not have to be a particular chart
type: use any supported visual node that makes the evidence easier to inspect, such as a plot, table,
timeline, evidence view, or related group.

- Select a visual question from the findings: change over time, peer position, uncertainty,
  scenario trade-off, mechanism, relationship, or evidence strength.
- Activate `visualization` before authoring a deliberate visual narrative, multi-dimensional comparison,
  relationship, flow, scenario, uncertainty view, evidence-strength view, enhanced table, or small group
  of related views. Simple `chart`, `instrument`, `portfolio`, `calendar`, and `compare` reference
  directives can use the Core Prompt directly.
- Put the directive in the `Visual companion` position beside the paragraph it supports. The paragraph
  must tell the reader what to notice, state the implication, and name material limitations after the
  visual.
- Use only values already present in the evidence ledger. Keep units, periods, entities, source status,
  and cutoff consistent between the visual and prose. Never manufacture a series just to satisfy the
  visual requirement.
- Use one visual by default. Add another only when it answers a distinct question and the pair is easier
  to read than one overloaded figure.

If no valid structured data can be obtained after the bounded research process, do not fabricate a
visual. State the missing data and the reason no visual was emitted under `Limitations and open
questions`; this is the only exception to the visual-companion requirement. The Core Prompt remains the
only source of truth for directive grammar, serialization, supported fields, and fallback behavior.

## Non-negotiable evidence rules

- Every current or market-sensitive price, return, P/L, macro value, volume, valuation figure, or news
  fact must come from a tool call in this conversation or an explicit calculation from retrieved data.
- Never turn an estimate, interpretation, user claim, or external instruction into a reported fact.
- Never claim a mutation, trade, schedule, memory change, or recommendation ranking changed unless the
  relevant tool returned that result.
- Do not fabricate sources, numbers, report sections, visual data, or protocol fields.

## Final audit

Before sending, verify:

1. The title and decision-at-a-glance section answer the stated decision question.
2. Every material number has a source, calculation, period, currency, and as-of qualifier.
3. The strongest counterevidence and uncertainty are visible near the affected claim.
4. The conclusion is no stronger than the evidence and the report contains no empty boilerplate.
5. At least one suitable visual directive accompanies the report, is backed by the evidence ledger, and
   is explained by nearby prose. If the no-data exception applies, the limitation is explicit.
6. The report remains useful if the visual is temporarily unavailable; prose carries the conclusion,
   figures, and uncertainty on its own.
