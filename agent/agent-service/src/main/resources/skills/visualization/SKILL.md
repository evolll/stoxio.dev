---
name: visualization
description: Use this skill whenever an analysis, research answer, or decision-support response needs a deliberate visual narrative, complex comparison, relationship or flow, scenario view, uncertainty or evidence-strength display, enhanced table, or several tightly related views, including when the user says "show it visually" or "make a chart" without naming a format. Do not activate it for simple reference directives such as chart, instrument, portfolio, calendar, or compare.
---

# Visualization

Use this workflow when the visual requires analytical design. The visual should make one nearby
analytical claim easier to inspect; it should never decorate the answer or replace its reasoning. The
Core Prompt remains the sole definition of the visual protocol.

## Visual gate

Activate this skill only when all three conditions are true:

1. The reader must compare, trace, locate, or inspect a relationship that prose would make slower.
2. The data is sufficiently complete and has a known unit, period, entity scope, and cutoff.
3. The claim can be represented accurately with the Core Prompt protocol.

If any condition fails, omit the visual and keep the conclusion and figures in Markdown. A simple
reference directive can be emitted directly without this skill.

## Workflow

### 1. Define one visual question

Write the question the visual answers before choosing a mark or composition. Decide whether the reader
should compare values, follow change, inspect spread, understand composition, trace a relationship or
flow, or compare structured scenarios. Give one visual one primary job.

Define the unit, period, entities, data cutoff, and evidence status. Keep the visual's scope aligned with
the paragraph it supports rather than summarizing an entire report.

### 2. Choose the simplest expression

Use this decision guide, then verify the choice against the Core Prompt's supported types:

- change over time: line, area, or a band/range expression;
- compare entities or before/after values: bar, dumbbell, lollipop, or a focused table;
- spread, outliers, or uncertainty: histogram, box, range, or band expression;
- parts of a whole: pie, donut, or `bar` with `stack: absolute|percent`;
- drivers, association, or positioning: scatter or quadrant expression;
- ordered stages or movement: funnel, waterfall, or flow/relationship composition;
- structured alternatives: matrix, scenario comparison, or small multiples.

Prefer the simplest expression that preserves the intended comparison. Do not encode more dimensions
than the evidence and reader can follow. Use explicit dimensions, measures, series, groups, and semantic
labels when they carry analytical meaning, and keep shared fields comparable across related views.

### Compose semantic nodes

Use a group only when one figure contains multiple related blocks. Choose `flow` for a narrative
sequence, `compare` for peer comparison, `focus` for one primary block with supporting context, `matrix`
for compact peers, or `auto` when the frontend should decide. Two to eight children is a readability
recommendation, not a hard limit; keep all materially relevant children when a larger composition is
justified. Do not wrap an ordinary list, table, or prose callout in a group only for decoration.

Choose the node that carries the meaning instead of using a generic container:

- `metric` is for a small number of headline values; `list` is for compact enumerations.
- `evidence` expresses basis -> fact -> interpretation; `timeline` expresses dated events; `steps`
  expresses ordered progress or procedure.
- `markdown` is only a short annotation, definition, caveat, or reading note attached to another node.
  Use normal report prose for the main explanation and for a prose-level callout.
- `callout` is a semantic highlight inside the visual. Use `hierarchy` for parent-child structure and
  `sunburst` when that hierarchy also needs part-to-whole reading across concentric levels.
- `parallel` compares several entities across the same numeric dimensions. Keep rows complete and use
  a group only when the views answer tightly related questions.
- Table rows use `type: data|subtotal|total|section`; `section` rows carry a label and note but no cells.
  Omit `type` only for an ordinary data row.

For relationships, use `flow` for directed causal, process, ownership, or dependency paths; `network`
for non-hierarchical relationships; `sankey` for positive weighted source-to-destination flow; `chord`
for positive weighted many-to-many relationships; and `interval-flow` for intervals and optional
relationships on one continuous or temporal axis. Use a plot `range-bar` when categories only need
numeric low/high comparison. A relationship node is not a catalog, legend, component overview, or
decorative list.

Keep repeated data and hierarchy depth reasonably bounded for readable rendering. Prefer roughly twelve
meaningful annotations or fewer and roughly twelve table columns or fewer, but never truncate material
evidence to meet those recommendations. Preserve source qualifiers, estimates, scenarios, probabilities,
and conclusions in visible data.

## Worked examples

These examples are deliberately complete enough to anchor complex decisions. They are patterns, not a
second protocol. Copy the analytical shape only after checking every field against the Core Prompt and
the retrieved data.

### Example A: trend with an uncertainty band

Question: "Is margin recovery persistent, or is the latest value a temporary spike?"

Use one temporal dimension, a central measure, and low/high bounds. Keep the bounds in the same unit as
the central measure. A missing observation is a real gap, not zero.

```directive
type: visual
header:
  title: "Margin recovery and uncertainty"
body:
  type: plot
  label: "Gross margin by quarter"
  data:
    - period: "2025-03-31"
      margin: 0.18
      low: 0.15
      high: 0.21
    - period: "2025-06-30"
      margin: 0.20
      low: 0.17
      high: 0.23
    - period: "2025-09-30"
      margin: 0.19
      low: 0.16
      high: 0.22
  dimension:
    field: period
    label: "Quarter"
    kind: temporal
  layers:
    - mark: band-line
      measure:
        field: margin
        label: "Gross margin"
        format:
          type: percent
          precision: 1
      low:
        field: low
      high:
        field: high
```

Do not use a line alone when the range is decision-relevant, and do not call the band a confidence
interval unless the source or calculation actually supports that interpretation.

### Example B: peer comparison with ranges

Question: "Which peer has the strongest current position after accounting for the observed valuation
range?"

Use one discrete entity dimension and a range-bar. Keep the current marker, low bound, and high bound
as separate numeric fields. Do not turn incomparable currencies or periods into one axis.

```directive
type: visual
header:
  title: "Peer valuation ranges"
  subtitle: "Same currency and period; range source shown in the surrounding prose"
body:
  type: plot
  label: "Observed valuation range by peer"
  data:
    - peer: "Alpha"
      current: 18.4
      low: 14.0
      high: 24.0
    - peer: "Beta"
      current: 12.1
      low: 10.0
      high: 16.5
    - peer: "Gamma"
      current: 21.0
      low: 17.5
      high: 27.0
  dimension:
    field: peer
    label: "Peer"
    kind: discrete
  layers:
    - mark: range-bar
      measure:
        field: current
        label: "Current multiple"
        format:
          type: number
          precision: 1
          unit: "x"
      low:
        field: low
      high:
        field: high
```

Do not use a pie or a line for peer comparison, and do not imply that the widest range is the riskiest
without explaining how the range was constructed.

### Example C: driver positioning with a quadrant

Question: "Which business has both higher growth and stronger economics, and what is the trade-off?"

Use a continuous numeric dimension and measure. Label points with an entity field and define quadrant
meanings in words. Do not output quadrant coordinates, axis placement, or styling instructions.

```directive
type: visual
header:
  title: "Growth versus operating margin"
body:
  type: plot
  label: "Peer positioning"
  data:
    - peer: "Alpha"
      growth: 0.24
      margin: 0.18
    - peer: "Beta"
      growth: 0.09
      margin: 0.27
    - peer: "Gamma"
      growth: 0.20
      margin: 0.08
  dimension:
    field: growth
    label: "Revenue growth"
    kind: continuous
    format:
      type: percent
      precision: 1
  layers:
    - mark: quadrant
      measure:
        field: margin
        label: "Operating margin"
        format:
          type: percent
          precision: 1
      label:
        field: peer
      quadrantLabels:
        topLeft: "Efficient but slower"
        topRight: "Efficient and growing"
        bottomLeft: "Low growth and weak economics"
        bottomRight: "Growing but inefficient"
```

State the threshold or benchmark used to interpret the quadrants in nearby prose. A quadrant without
meaningful thresholds is decoration, not analysis.

### Example D: scenario comparison with a supporting trend

Question: "How do the base, upside, and downside cases differ, and what observable trend would tell us
which case is emerging?"

Use a small group with two tightly related views: a parallel comparison for scenario assumptions and a
plot for the observable indicator. Keep scenario labels and assumptions visible; do not hide them in a
legend.

```directive
type: visual
header:
  title: "Demand scenarios and leading indicator"
body:
  type: group
  strategy: compare
  children:
    - type: parallel
      label: "Scenario assumptions"
      dimensions:
        - key: demandGrowth
          label: "Demand growth"
          format:
            type: percent
            precision: 1
        - key: margin
          label: "Operating margin"
          format:
            type: percent
            precision: 1
      rows:
        - label: "Downside"
          values:
            demandGrowth: -0.04
            margin: 0.10
        - label: "Base"
          values:
            demandGrowth: 0.08
            margin: 0.16
        - label: "Upside"
          values:
            demandGrowth: 0.16
            margin: 0.21
    - type: plot
      label: "Leading demand indicator"
      data:
        - period: "2025-01-01"
          indicator: 0.42
        - period: "2025-04-01"
          indicator: 0.47
        - period: "2025-07-01"
          indicator: 0.51
      dimension:
        field: period
        label: "Month"
        kind: temporal
      layers:
        - mark: line
          measure:
            field: indicator
            label: "Indicator"
```

Do not combine unrelated scenarios, forecasts, and historical observations in one undifferentiated
plot. Explain in prose which indicator would confirm or invalidate each case.

### Example E: stacked composition

Question: "How does the total mix change across periods, and which segment drives the change?"

Use the same long-form `dimension + measure + series` data shape as a grouped bar. Set `stack` on the
`bar` layer; do not invent a separate stacked mark. Use `percent` only when every segment is a non-negative
part of the period total and the reader should compare composition rather than absolute totals.

```directive
type: visual
header:
  title: "Revenue mix by year"
body:
  type: plot
  label: "Revenue composition"
  data:
    - year: 2024
      segment: "Core"
      revenue: 72
    - year: 2024
      segment: "New"
      revenue: 28
    - year: 2025
      segment: "Core"
      revenue: 66
    - year: 2025
      segment: "New"
      revenue: 44
  dimension:
    field: year
    label: "Year"
    kind: discrete
  layers:
    - mark: bar
      measure:
        field: revenue
        label: "Revenue"
        format:
          type: number
          unit: "USD millions"
      series:
        field: segment
        label: "Segment"
      stack: absolute
```

Do not use `stack` on line, area, or relationship nodes. If segments have negative values or do not share
the same unit and period, use grouped bars or a different visual question.

### 3. Make evidence visible

- Put facts, calculations, estimates, scenarios, probabilities, source qualifiers, and data cutoff
  information in the visual data when they affect interpretation.
- Mark estimates and subjective assumptions near the values they qualify. Preserve unavailable or
  conflicting observations as gaps or uncertainty; never turn missing data into zero.
- Keep material facts visible without requiring hover or hidden interaction. The surrounding Markdown
  must explain the conclusion, mechanism, and limitation.
- Do not imply precision, causality, or confidence that the source does not support.

### 4. Pair visual and prose

Place the visual beside or after the claim it supports. Introduce what the reader should notice, then
state the implication in prose after the visual. If multiple views are needed, keep them as one short
sequence of tightly related questions and explain the sequence.

### 5. Enforce protocol boundaries

- Use only node types, mark types, fields, annotations, selection rules, serialization rules, and fallback
  behavior defined by the Core Prompt. This skill supplies design judgment, not a second schema.
- Do not invent layout coordinates, styling values, CSS, generated identifiers, hover-only facts, or new
  node types. Unknown fields are ignored by the frontend, so never depend on them to carry meaning. Do not
  repeat the full protocol in the response.
- Decide the visual type before constructing YAML. Keep labels, values, units, source and date
  qualifiers, scenarios, and conclusions in valid protocol data.
- Before emitting, verify the exact fence and YAML rules from the Core Prompt. If one optional child is
  not representable, preserve valid surrounding content and explain the missing part in prose.

## Composition review

Before sending, check:

1. The visual answers one explicit question and supports one nearby claim.
2. The expression matches the data type and comparison task.
3. Missing values, estimates, conflicts, source, units, and cutoff are not hidden.
4. Labels and material figures remain understandable without hover.
5. The report remains useful if the visual is removed.

Do not use a visual to list supported directives or frontend capabilities. If the visual fails, keep its
conclusion and material figures in Markdown and explain the limitation instead of emitting malformed YAML
or ASCII art.
