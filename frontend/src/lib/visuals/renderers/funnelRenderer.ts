import { scaleBand, scaleLinear } from "d3-scale";
import type { VisualDatum } from "../types";
import { PLOT_HEIGHT, truncateLabel } from "../geometry/shared";
import { formatPlotValue } from "./format";
import { createPlotSvg } from "./svg";
import { categoryValues, numberValue } from "./plotHelpers";
import { horizontalBounds } from "./cartesianAxes";
import type { PlotRenderContext } from "./types";

interface FunnelBounds {
    height: number;
    plotBottom: number;
    plotLeft: number;
    plotRight: number;
    plotTop: number;
}

interface FunnelStage {
    category: string;
    datum: VisualDatum;
    index: number;
    nextWidth: number;
    topWidth: number;
    y: number;
    nextY: number;
}

export function renderFunnel(context: PlotRenderContext): void {
    const { node, width, locale, onReadout } = context;
    const categories = categoryValues(node);
    const values = node.data.map((datum) => Math.max(0, numberValue(datum, node.encoding.y.field)));
    const maximum = Math.max(...values, 1);
    const baseBounds = horizontalBounds(width);
    const height = Math.max(PLOT_HEIGHT, categories.length * 52 + 68);
    const bounds: FunnelBounds = {
        height,
        plotBottom: height - 36,
        plotLeft: width < 480 ? 100 : 154,
        plotRight: width - (width < 480 ? 72 : 98),
        plotTop: baseBounds.plotTop,
    };
    const yScale = scaleBand(categories, [bounds.plotTop, bounds.plotBottom]).paddingInner(0.08).paddingOuter(0.08);
    const widthScale = scaleLinear([0, maximum], [0, bounds.plotRight - bounds.plotLeft]);
    const xCenter = (bounds.plotLeft + bounds.plotRight) / 2;
    const stages = node.data.map((datum, index) => {
        const category = String(datum[node.encoding.x.field]);
        const value = Math.max(0, numberValue(datum, node.encoding.y.field));
        const nextValue = index + 1 < values.length ? values[index + 1]! : value * 0.78;
        const y = yScale(category) ?? bounds.plotTop;
        return {
            category,
            datum,
            index,
            nextWidth: Math.max(18, widthScale(nextValue)),
            topWidth: Math.max(18, widthScale(value)),
            y,
            nextY: y + yScale.bandwidth(),
        } satisfies FunnelStage;
    });
    const svg = createPlotSvg(context.container, width, bounds.height, context.ariaLabel);
    renderFunnelAxisLabels(svg, stages, bounds, node, locale, width);

    const marks = svg
        .append("g")
        .selectAll<SVGGElement, FunnelStage>("g")
        .data(stages)
        .join("g")
        .attr("class", "cursor-pointer outline-none transition-opacity motion-reduce:transition-none")
        .attr("role", "graphics-symbol")
        .attr("aria-label", (stage) => funnelReadout(node, stage.datum, locale));

    marks.append("title").text((stage) => funnelReadout(node, stage.datum, locale));

    marks
        .append("path")
        .attr("d", (stage) => funnelPath(stage, xCenter))
        .attr("class", "fill-chart-1 stroke-background stroke-[1.5]")
        .attr("fill-opacity", (stage) => funnelOpacity(stage.index, stages.length));

    marks.on("pointerenter", (_event, stage) => activate(stage)).on("pointerleave", clear);

    function activate(stage: FunnelStage): void {
        marks.classed("opacity-25", (candidate) => candidate !== stage);
        onReadout(funnelReadout(node, stage.datum, locale));
    }

    function clear(): void {
        marks.classed("opacity-25", false);
        onReadout(null);
    }
}

function funnelPath(stage: FunnelStage, xCenter: number): string {
    const topHalf = stage.topWidth / 2;
    const nextHalf = stage.nextWidth / 2;
    return [
        `M${xCenter - topHalf},${stage.y}`,
        `L${xCenter + topHalf},${stage.y}`,
        `L${xCenter + nextHalf},${stage.nextY}`,
        `L${xCenter - nextHalf},${stage.nextY}`,
        "Z",
    ].join(" ");
}

function funnelOpacity(index: number, count: number): number {
    if (count <= 1) {
        return 0.82;
    }
    return 0.88 - (index / (count - 1)) * 0.36;
}

function renderFunnelAxisLabels(
    svg: ReturnType<typeof createPlotSvg>,
    stages: FunnelStage[],
    bounds: FunnelBounds,
    node: PlotRenderContext["node"],
    locale: string,
    width: number,
): void {
    const labels = svg.append("g").attr("aria-hidden", "true");
    labels
        .selectAll<SVGTextElement, FunnelStage>("text.stage-label")
        .data(stages)
        .join("text")
        .attr("x", bounds.plotLeft - 14)
        .attr("y", (stage) => stage.y + (stage.nextY - stage.y) / 2 + 4)
        .attr("text-anchor", "end")
        .attr("font-family", "inherit")
        .attr("font-size", 12)
        .attr("class", "fill-foreground")
        .text((stage) => truncateLabel(stage.category, width < 480 ? 10 : 20));

    labels
        .selectAll<SVGTextElement, FunnelStage>("text.stage-value")
        .data(stages)
        .join("text")
        .attr("x", bounds.plotRight + 14)
        .attr("y", (stage) => stage.y + (stage.nextY - stage.y) / 2 + 4)
        .attr("text-anchor", "start")
        .attr("font-family", "inherit")
        .attr("font-size", 12)
        .attr("font-weight", 600)
        .attr("class", "fill-foreground tabular-nums")
        .text((stage) => formatPlotValue(node, numberValue(stage.datum, node.encoding.y.field), locale));
}

function funnelReadout(node: PlotRenderContext["node"], datum: VisualDatum, locale: string): string {
    return `${datum[node.encoding.x.field]} · ${formatPlotValue(node, numberValue(datum, node.encoding.y.field), locale)}`;
}
