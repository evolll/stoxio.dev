import { renderBarPlot } from "./barRenderer";
import { renderLinePlot } from "./lineRenderer";
import { renderArea } from "./areaRenderer";
import { renderBandLine } from "./bandLineRenderer";
import { renderHeatmap } from "./heatmapRenderer";
import { renderPie } from "./pieRenderer";
import { renderRadar } from "./radarRenderer";
import { renderStackedBar } from "./stackedBarRenderer";
import { renderScatter } from "./scatterRenderer";
import { renderQuadrant } from "./quadrantRenderer";
import { renderBox } from "./boxRenderer";
import { renderBullet } from "./bulletRenderer";
import { renderDumbbell } from "./dumbbellRenderer";
import { renderFunnel } from "./funnelRenderer";
import { renderHistogram } from "./histogramRenderer";
import { renderLollipop } from "./lollipopRenderer";
import { renderRangeBar } from "./rangeBarRenderer";
import { renderWaterfall } from "./waterfallRenderer";
import { renderFacetPlot } from "./facetRenderer";
import { renderLayeredPlot } from "./layeredRenderer";
import { clearPlot } from "./svg";
import type { VisualPlotMark } from "../types";
import { canOverlayLayers, compileLayeredPlot, compilePlotLayer, validPlotLayers } from "./plotCompiler";
import type { PlotRenderContext, VisualPlotRenderContext } from "./types";
import { renderAppearanceLegend } from "./legend";

export type PlotRenderer = (context: PlotRenderContext) => void;

export const PLOT_RENDERERS: Readonly<Record<VisualPlotMark, PlotRenderer>> = {
    bar: renderBarPlot,
    line: renderLinePlot,
    area: renderArea,
    "band-line": renderBandLine,
    scatter: renderScatter,
    bubble: renderScatter,
    quadrant: renderQuadrant,
    pie: renderPie,
    donut: renderPie,
    heatmap: renderHeatmap,
    radar: renderRadar,
    histogram: renderHistogram,
    "range-bar": renderRangeBar,
    dumbbell: renderDumbbell,
    lollipop: renderLollipop,
    bullet: renderBullet,
    waterfall: renderWaterfall,
    box: renderBox,
    funnel: renderFunnel,
};

export function renderPlot(context: VisualPlotRenderContext): void {
    clearPlot(context.container);
    try {
        renderPlotContent(context);
    } catch {
        clearPlot(context.container);
        renderUnavailable(context.container, context.unavailableLabel);
    }
}

function renderPlotContent(context: VisualPlotRenderContext): void {
    if (context.node.facet) {
        renderFacetPlot(context);
        return;
    }
    const layers = validPlotLayers(context.node);
    if (layers.length === 0) {
        renderUnavailable(context.container, context.unavailableLabel);
        return;
    }
    if (canOverlayLayers(layers)) {
        const node = compileLayeredPlot(context.node, layers);
        renderLayeredPlot({ ...context, node });
        return;
    }
    if (layers.length === 1) {
        renderCompiledPlot({ ...context, node: compilePlotLayer(context.node, layers[0]!) });
        return;
    }
    renderPlotPanels(context, layers);
}

export function renderCompiledPlot(context: PlotRenderContext): void {
    if (context.node.mark === "bar" && context.node.stack) {
        renderStackedBar(context);
    } else {
        PLOT_RENDERERS[context.node.mark](context);
    }
    renderAppearanceLegend(context.container, context.node);
}

function renderPlotPanels(context: VisualPlotRenderContext, layers: ReturnType<typeof validPlotLayers>): void {
    const host = document.createElement("div");
    host.className = "grid min-w-0 grid-cols-1 gap-4 sm:grid-cols-2";
    context.container.append(host);
    for (const layer of layers) {
        const panel = document.createElement("section");
        panel.className = "min-w-0";
        const label = layer.measure.label ?? layer.measure.field;
        const heading = document.createElement("h4");
        heading.className = "mb-1 text-xs font-medium text-muted-foreground";
        heading.textContent = label;
        const plotHost = document.createElement("div");
        panel.append(heading, plotHost);
        host.append(panel);
        renderCompiledPlotSafely({
            ...context,
            container: plotHost,
            node: compilePlotLayer(context.node, layer),
            width: Math.max(300, Math.floor(context.width / 2 - 12)),
            ariaLabel: `${context.ariaLabel} · ${label}`,
            onReadout: (value) => context.onReadout(value ? `${label} · ${value}` : null),
        });
    }
}

function renderCompiledPlotSafely(context: PlotRenderContext): void {
    try {
        renderCompiledPlot(context);
    } catch {
        clearPlot(context.container);
        renderUnavailable(context.container, context.unavailableLabel);
    }
}

function renderUnavailable(container: HTMLElement, label: string): void {
    const fallback = document.createElement("div");
    fallback.className = "rounded-lg bg-muted/45 px-4 py-5 text-sm text-muted-foreground";
    fallback.textContent = label;
    container.append(fallback);
}

export { clearPlot };
