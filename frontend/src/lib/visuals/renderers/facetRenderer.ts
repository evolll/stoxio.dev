import { select } from "d3-selection";
import { unique } from "../geometry/shared";
import type { VisualPlotLayer, VisualPlotNode } from "../types";
import { validPlotLayers } from "./plotCompiler";
import { renderPlot } from "./plotRenderer";
import type { VisualPlotRenderContext } from "./types";

export function renderFacetPlot(context: VisualPlotRenderContext): void {
    const facet = context.node.facet;
    if (!facet) {
        return;
    }
    const keys = unique(context.node.data.map((datum) => String(datum[facet.field])));
    const measureDomains =
        facet.scales === "shared" ? sharedDomains(context.node, validPlotLayers(context.node)) : undefined;
    const host = select(context.container)
        .append("div")
        .attr("data-visual-facet", "")
        .attr("class", "grid min-w-0 grid-cols-1 items-stretch gap-4 sm:grid-cols-2 [&>*]:h-full");

    for (const key of keys) {
        const panel = host.append("section").attr("class", "min-w-0");
        panel.append("h4").attr("class", "mb-1 text-xs font-medium text-muted-foreground").text(key);
        const panelHost = panel.append("div").node();
        if (!panelHost) {
            continue;
        }
        const panelNode: VisualPlotNode = {
            ...context.node,
            data: context.node.data.filter((datum) => String(datum[facet.field]) === key),
            facet: undefined,
            ...(measureDomains ? { measureDomains } : {}),
        };
        renderPlot({
            ...context,
            container: panelHost,
            node: panelNode,
            width: Math.max(300, Math.floor(context.width / 2 - 12)),
            ariaLabel: `${context.ariaLabel} · ${key}`,
            onReadout: (value) => context.onReadout(value ? `${key} · ${value}` : null),
        });
    }
}

function sharedDomains(node: VisualPlotNode, layers: VisualPlotLayer[]): Record<string, [number, number]> {
    const domains: Record<string, [number, number]> = {};
    for (const layer of layers) {
        const values = node.data
            .map((datum) => datum[layer.measure.field])
            .filter((value): value is number => typeof value === "number" && Number.isFinite(value));
        if (values.length === 0) {
            continue;
        }
        const minimum = layer.measure.scale === "log" ? Math.min(...values) : Math.min(0, ...values);
        const maximum = Math.max(...values);
        domains[layer.measure.field] =
            minimum === maximum
                ? [minimum === 0 ? -1 : minimum * 0.9, maximum === 0 ? 1 : maximum * 1.1]
                : [minimum, maximum];
    }
    return domains;
}
