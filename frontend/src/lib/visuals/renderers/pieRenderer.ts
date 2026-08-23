import { arc, pie, type PieArcDatum } from "d3-shape";
import { PLOT_HEIGHT } from "../geometry/shared";
import { formatPlotValue } from "./format";
import { renderPlotLegend } from "./legend";
import { createPlotSvg } from "./svg";
import { createPlotColorTheme, PLOT_THEME } from "./theme";
import { categoryValues, numberValue } from "./plotHelpers";
import type { VisualDatum } from "../types";
import type { PlotRenderContext } from "./types";
export function renderPie(context: PlotRenderContext): void {
    const { node, width, locale, onReadout } = context;
    const categories = categoryValues(node);
    const colorTheme = createPlotColorTheme(categories);
    const radius = Math.min(width * 0.32, PLOT_HEIGHT * 0.38);
    const centerX = width / 2;
    const centerY = PLOT_HEIGHT / 2;
    const svg = createPlotSvg(context.container, width, PLOT_HEIGHT, context.ariaLabel);
    const pieLayout = pie<VisualDatum>()
        .sort(null)
        .value((datum) => numberValue(datum, node.encoding.y.field));
    const arcGenerator = arc<PieArcDatum<VisualDatum>>()
        .innerRadius(node.mark === "donut" ? radius * 0.56 : 0)
        .outerRadius(radius);
    const arcs = svg
        .append("g")
        .attr("transform", `translate(${centerX},${centerY})`)
        .selectAll<SVGPathElement, PieArcDatum<VisualDatum>>("path")
        .data(pieLayout(node.data))
        .join("path")
        .attr("d", arcGenerator)
        .attr(
            "class",
            (slice) =>
                `${colorTheme(String(slice.data[node.encoding.x.field])).textClass} cursor-pointer transition-opacity motion-reduce:transition-none`,
        )
        .attr("fill", "currentColor")
        .attr("stroke", PLOT_THEME.background)
        .attr("stroke-width", 2)
        .attr("role", "graphics-symbol")
        .attr(
            "aria-label",
            (slice) =>
                `${slice.data[node.encoding.x.field]} · ${formatPlotValue(node, slice.data[node.encoding.y.field] as number, locale)}`,
        );
    arcs.on("pointerenter", (_event, slice) => {
        arcs.classed("opacity-25", (candidate) => candidate !== slice);
        onReadout(
            `${slice.data[node.encoding.x.field]} · ${formatPlotValue(node, numberValue(slice.data, node.encoding.y.field), locale)}`,
        );
    }).on("pointerleave", () => {
        arcs.classed("opacity-25", false);
        onReadout(null);
    });
    const labels = svg.append("g").attr("aria-hidden", "true");
    for (const slice of pieLayout(node.data)) {
        if (slice.endAngle - slice.startAngle < 0.22) {
            continue;
        }
        const [x, y] = arcGenerator.centroid(slice);
        labels
            .append("text")
            .attr("x", centerX + x)
            .attr("y", centerY + y + 4)
            .attr("text-anchor", "middle")
            .attr("font-family", "inherit")
            .attr("font-size", 11)
            .attr("class", "pointer-events-none fill-foreground")
            .text(String(slice.data[node.encoding.x.field]));
    }
    renderPlotLegend({
        container: context.container,
        node,
        items: categories.map((category) => ({ key: category, label: category })),
        backgroundClass: (category) => colorTheme(category).backgroundClass,
        onActivate: (category) =>
            arcs.classed("opacity-25", (slice) => String(slice.data[node.encoding.x.field]) !== category),
        onClear: () => arcs.classed("opacity-25", false),
    });
}
