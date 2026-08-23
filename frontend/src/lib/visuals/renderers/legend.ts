import { select } from "d3-selection";
import type { RenderablePlotNode as VisualPlotNode } from "./plotModel";
import { appearanceDasharray } from "./appearance";

interface PlotLegendItem {
    key: string;
    label: string;
}

export function renderAppearanceLegend(container: HTMLElement, node: VisualPlotNode): void {
    if (!node.appearance || typeof node.appearance === "string") {
        return;
    }
    const items = Object.entries(node.appearance.styles).map(([label, style]) => ({ label, style }));
    const legend = select(container)
        .insert("div", "svg")
        .attr("data-visual-appearance-legend", "")
        .attr("role", "list")
        .attr("class", "flex min-h-6 flex-wrap items-center gap-x-3 gap-y-1 pt-0.5 pb-1");
    const itemSelection = legend
        .selectAll<HTMLSpanElement, (typeof items)[number]>("span")
        .data(items)
        .join("span")
        .attr("role", "listitem")
        .attr("tabindex", 0)
        .attr("class", legendItemClass(false));
    const swatches = itemSelection
        .append("svg")
        .attr("viewBox", "0 0 18 8")
        .attr("width", 18)
        .attr("height", 8)
        .attr("aria-hidden", "true");
    swatches
        .append("line")
        .attr("x1", 1)
        .attr("x2", 17)
        .attr("y1", 4)
        .attr("y2", 4)
        .attr("stroke", "currentColor")
        .attr("stroke-width", 2.5)
        .attr("stroke-dasharray", (item) => appearanceDasharray(item.style))
        .attr("opacity", (item) => (item.style === "muted" ? 0.38 : 1));
    itemSelection.append("span").text((item) => item.label);

    const marks = select(container).selectAll<SVGElement, unknown>("[data-appearance-value]");
    const activate = (item: (typeof items)[number]): void => {
        itemSelection.attr("class", (candidate) => legendItemClass(candidate.label === item.label));
        marks.classed("opacity-20", function () {
            return select(this).attr("data-appearance-value") !== item.label;
        });
    };
    const clear = (): void => {
        itemSelection.attr("class", legendItemClass(false));
        marks.classed("opacity-20", false);
    };
    itemSelection
        .on("pointerenter", (_event, item) => activate(item))
        .on("pointerleave", clear)
        .on("focus", (_event, item) => activate(item))
        .on("blur", clear);
}

interface PlotLegendOptions {
    container: HTMLElement;
    node: VisualPlotNode;
    backgroundClass: (series: string) => string;
    onActivate: (series: string) => void;
    onClear: () => void;
    items?: PlotLegendItem[];
    swatchMode?: "line" | "square";
}

export function renderPlotLegend(options: PlotLegendOptions): void {
    const items = options.items ?? buildLegendItems(options.node);
    const legend = select(options.container)
        .insert("div", "svg")
        .attr("data-visual-legend", "")
        .attr("role", "list")
        .attr("class", "flex min-h-6 flex-wrap items-center gap-x-3 gap-y-1 pt-0.5 pb-1");

    const itemSelection = legend
        .selectAll<HTMLSpanElement, PlotLegendItem>("span")
        .data(items, (item) => item.key)
        .join("span")
        .attr("role", "listitem")
        .attr("tabindex", 0)
        .attr("class", legendItemClass(false));

    itemSelection
        .append("span")
        .attr("aria-hidden", "true")
        .attr("class", (item) =>
            [
                "inline-block shrink-0",
                (options.swatchMode ?? legendSwatchMode(options.node.mark)) === "line"
                    ? "h-[3px] w-4 rounded-full"
                    : "size-2.5 rounded-sm",
                options.backgroundClass(item.key),
            ].join(" "),
        );

    itemSelection.append("span").text((item) => item.label);

    function activate(item: PlotLegendItem): void {
        itemSelection.attr("class", (candidate) => legendItemClass(candidate.key === item.key));
        options.onActivate(item.key);
    }

    function clear(): void {
        itemSelection.attr("class", legendItemClass(false));
        options.onClear();
    }

    itemSelection
        .on("pointerenter", (_event, item) => activate(item))
        .on("pointerleave", clear)
        .on("focus", (_event, item) => activate(item))
        .on("blur", clear);
}

function legendSwatchMode(mark: VisualPlotNode["mark"]): "line" | "square" {
    return mark === "line" || mark === "area" || mark === "band-line" ? "line" : "square";
}

function legendItemClass(active: boolean): string {
    const stateClass = active ? "bg-muted text-foreground" : "text-muted-foreground";
    return `inline-flex items-center gap-1.5 rounded-md px-1.5 py-1 text-xs leading-tight transition-colors motion-reduce:transition-none ${stateClass}`;
}

function buildLegendItems(node: VisualPlotNode): PlotLegendItem[] {
    const seriesField = node.encoding.series?.field;
    if (!seriesField) {
        return [{ key: "", label: node.label ?? node.encoding.y.label ?? node.encoding.y.field }];
    }
    return Array.from(new Set(node.data.map((datum) => String(datum[seriesField])))).map((series) => ({
        key: series,
        label: series,
    }));
}
