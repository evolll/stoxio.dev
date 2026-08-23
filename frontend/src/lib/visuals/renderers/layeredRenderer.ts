import { axisBottom, axisLeft, axisRight } from "d3-axis";
import { scaleBand } from "d3-scale";
import { line, area } from "d3-shape";
import type { Selection } from "d3-selection";
import { unique } from "../geometry/shared";
import { formatPlotValue } from "./format";
import { renderPlotLegend } from "./legend";
import { createPlotSvg, styleCategoryAxis, styleValueAxis } from "./svg";
import { createPlotColorTheme, PLOT_THEME } from "./theme";
import { categoryValues, createValueScale, numberValue, valueDomain, verticalBounds } from "./plotHelpers";
import type { VisualDatum } from "../types";
import type { RenderablePlotLayer as VisualPlotLayer, RenderablePlotNode as VisualPlotNode } from "./plotModel";
import type { PlotRenderContext } from "./types";

interface LayerRuntime {
    key: string;
    mark: VisualPlotLayer["mark"];
    valueField: string;
    valueFormatNode: VisualPlotNode;
    scale: ReturnType<typeof createValueScale>;
    group: Selection<SVGGElement, unknown, null, undefined>;
}

export function renderLayeredPlot(context: PlotRenderContext): void {
    const { node, width, locale, onReadout } = context;
    const layers = [{ mark: node.mark, y: node.encoding.y }, ...(node.layers ?? [])];
    if (layers.length < 2) {
        return;
    }
    const bounds = verticalBounds(width);
    const categories = categoryValues(node);
    const categoryScale = scaleBand(categories, [bounds.plotLeft, bounds.plotRight]).padding(0.24);
    const primaryValues = node.data.map((datum) => numberValue(datum, layers[0]!.y.field));
    const primaryScale = createValueScale(node, primaryValues, [bounds.plotBottom, bounds.plotTop]);
    const secondaryLayer = layers[1];
    const secondaryValues = node.data.map((datum) => numberValue(datum, secondaryLayer!.y.field));
    const secondaryNode: VisualPlotNode = {
        ...node,
        encoding: { ...node.encoding, y: secondaryLayer!.y },
        scale: secondaryLayer!.y.scale,
        domain: undefined,
    };
    const sharedScale = compatibleMeasures(node.encoding.y, secondaryLayer!.y) && node.scale === secondaryNode.scale;
    const secondaryScale = sharedScale
        ? primaryScale
        : createValueScale(secondaryNode, secondaryValues, [bounds.plotBottom, bounds.plotTop]);
    const svg = createPlotSvg(context.container, width, bounds.height, context.ariaLabel);
    const primaryAxis = svg
        .append("g")
        .attr("transform", `translate(${bounds.plotLeft},0)`)
        .call(
            axisLeft(primaryScale)
                .ticks(5)
                .tickSize(-(bounds.plotRight - bounds.plotLeft))
                .tickPadding(9),
        );
    styleValueAxis(primaryAxis);
    const categoryAxis = svg
        .append("g")
        .attr("transform", `translate(0,${bounds.plotBottom})`)
        .call(
            axisBottom(categoryScale)
                .tickSize(0)
                .tickPadding(12)
                .tickFormat((value) => String(value).slice(0, width < 480 ? 7 : 12)),
        );
    styleCategoryAxis(categoryAxis);
    if (!sharedScale) {
        const secondaryAxis = svg
            .append("g")
            .attr("transform", `translate(${bounds.plotRight},0)`)
            .call(axisRight(secondaryScale).ticks(5).tickSize(0).tickPadding(9));
        styleValueAxis(secondaryAxis);
    }
    const layerKeys = layers.map((layer) => layer.y.label ?? layer.y.field);
    const theme = createPlotColorTheme(layerKeys);
    const runtimeLayers: LayerRuntime[] = [];
    layers.forEach((layer, index) => {
        const key = layer.y.label ?? layer.y.field;
        const valueFormatNode: VisualPlotNode = {
            ...node,
            encoding: { ...node.encoding, y: layer.y },
        };
        const scale = index === 0 ? primaryScale : secondaryScale;
        const group = svg
            .append("g")
            .attr("data-visual-layer", key)
            .attr("class", `${theme(key).textClass} transition-opacity motion-reduce:transition-none`);
        runtimeLayers.push({ key, mark: layer.mark, valueField: layer.y.field, valueFormatNode, scale, group });
        if (layer.mark === "bar") {
            renderBars(
                group,
                node,
                layer.y.field,
                scale,
                categoryScale,
                bounds,
                key,
                valueFormatNode,
                locale,
                onReadout,
            );
        } else if (layer.mark === "area") {
            renderLineLayer(
                group,
                node,
                layer.y.field,
                scale,
                categoryScale,
                bounds,
                key,
                valueFormatNode,
                locale,
                onReadout,
                true,
            );
        } else {
            renderLineLayer(
                group,
                node,
                layer.y.field,
                scale,
                categoryScale,
                bounds,
                key,
                valueFormatNode,
                locale,
                onReadout,
                false,
            );
        }
    });
    renderPlotLegend({
        container: context.container,
        node,
        items: layerKeys.map((key) => ({ key, label: key })),
        backgroundClass: (key) => theme(key).backgroundClass,
        onActivate: (key) => runtimeLayers.forEach((layer) => layer.group.classed("opacity-25", layer.key !== key)),
        onClear: () => runtimeLayers.forEach((layer) => layer.group.classed("opacity-25", false)),
        swatchMode: layers.some((layer) => layer.mark === "line" || layer.mark === "area") ? "line" : "square",
    });
}

function compatibleMeasures(
    primary: VisualPlotNode["encoding"]["y"],
    secondary: VisualPlotNode["encoding"]["y"],
): boolean {
    return primary.format?.type === secondary.format?.type && primary.format?.unit === secondary.format?.unit;
}

function renderBars(
    group: LayerRuntime["group"],
    node: VisualPlotNode,
    field: string,
    scale: LayerRuntime["scale"],
    categoryScale: ReturnType<typeof scaleBand<string>>,
    bounds: ReturnType<typeof verticalBounds>,
    key: string,
    valueNode: VisualPlotNode,
    locale: string,
    onReadout: (value: string | null) => void,
): void {
    const baseline = scale(
        node.scale === "log" ? (valueDomain(node, [numberValue(node.data[0] ?? {}, field)])[0] ?? 1) : 0,
    );
    const bars = group
        .selectAll<SVGRectElement, VisualDatum>("rect")
        .data(node.data)
        .join("rect")
        .attr("x", (datum) => categoryScale(String(datum[node.encoding.x.field])) ?? bounds.plotLeft)
        .attr("y", (datum) => Math.min(baseline, scale(numberValue(datum, field))))
        .attr("width", categoryScale.bandwidth())
        .attr("height", (datum) => Math.max(1, Math.abs(scale(numberValue(datum, field)) - baseline)))
        .attr("rx", 3)
        .attr("fill", "currentColor")
        .attr("role", "graphics-symbol")
        .attr(
            "aria-label",
            (datum) =>
                `${datum[node.encoding.x.field]} · ${key} · ${formatPlotValue(valueNode, numberValue(datum, field), locale)}`,
        );
    bars.on("pointerenter", (_event, datum) => {
        bars.classed("opacity-30", (candidate) => candidate !== datum);
        onReadout(
            `${datum[node.encoding.x.field]} · ${key} · ${formatPlotValue(valueNode, numberValue(datum, field), locale)}`,
        );
    }).on("pointerleave", () => {
        bars.classed("opacity-30", false);
        onReadout(null);
    });
}

function renderLineLayer(
    group: LayerRuntime["group"],
    node: VisualPlotNode,
    field: string,
    scale: LayerRuntime["scale"],
    categoryScale: ReturnType<typeof scaleBand<string>>,
    bounds: ReturnType<typeof verticalBounds>,
    key: string,
    valueNode: VisualPlotNode,
    locale: string,
    onReadout: (value: string | null) => void,
    filled: boolean,
): void {
    const values = unique(node.data.map((datum) => String(datum[node.encoding.x.field])));
    const rows = values
        .map((category) => node.data.find((datum) => String(datum[node.encoding.x.field]) === category))
        .filter((datum): datum is VisualDatum => Boolean(datum));
    const points = rows.map((datum) => ({
        datum,
        x: (categoryScale(String(datum[node.encoding.x.field])) ?? bounds.plotLeft) + categoryScale.bandwidth() / 2,
        y: scale(numberValue(datum, field)),
    }));
    const lineGenerator = line<(typeof points)[number]>()
        .x((point) => point.x)
        .y((point) => point.y);
    if (filled) {
        const areaGenerator = area<(typeof points)[number]>()
            .x((point) => point.x)
            .y0(bounds.plotBottom)
            .y1((point) => point.y);
        group
            .append("path")
            .attr("d", areaGenerator(points) ?? "")
            .attr("fill", "currentColor")
            .attr("fill-opacity", 0.12)
            .attr("stroke", "none");
    }
    group
        .append("path")
        .attr("d", lineGenerator(points) ?? "")
        .attr("fill", "none")
        .attr("stroke", "currentColor")
        .attr("stroke-width", 2.4);
    const circles = group
        .selectAll<SVGCircleElement, (typeof points)[number]>("circle")
        .data(points)
        .join("circle")
        .attr("cx", (point) => point.x)
        .attr("cy", (point) => point.y)
        .attr("r", 3.5)
        .attr("fill", PLOT_THEME.background)
        .attr("stroke", "currentColor")
        .attr("stroke-width", 2)
        .attr("role", "graphics-symbol")
        .attr(
            "aria-label",
            (point) =>
                `${point.datum[node.encoding.x.field]} · ${key} · ${formatPlotValue(valueNode, numberValue(point.datum, field), locale)}`,
        );
    circles
        .on("pointerenter", (_event, point) => {
            circles.classed("opacity-30", (candidate) => candidate !== point);
            onReadout(
                `${point.datum[node.encoding.x.field]} · ${key} · ${formatPlotValue(valueNode, numberValue(point.datum, field), locale)}`,
            );
        })
        .on("pointerleave", () => {
            circles.classed("opacity-30", false);
            onReadout(null);
        });
    const last = points[points.length - 1];
    if (last) {
        group
            .append("text")
            .attr("x", last.x + 8)
            .attr("y", last.y + 4)
            .attr("class", "pointer-events-none fill-foreground tabular-nums")
            .attr("font-size", 11)
            .text(formatPlotValue(valueNode, numberValue(last.datum, field), locale));
    }
}
