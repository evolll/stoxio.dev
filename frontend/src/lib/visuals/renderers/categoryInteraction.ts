import { pointer, type Selection } from "d3-selection";
import type { CartesianBounds } from "./plotHelpers";

export function renderCategoryInteraction(
    svg: Selection<SVGSVGElement, unknown, null, undefined>,
    bounds: CartesianBounds,
    categories: string[],
    categoryScale: { (value: string): number | undefined },
    onCategory: (category: string) => void,
    onClear: () => void,
): void {
    const focusLayer = svg.append("g").attr("display", "none");
    focusLayer
        .append("rect")
        .attr("y", bounds.plotTop)
        .attr("width", 26)
        .attr("height", bounds.plotBottom - bounds.plotTop)
        .attr("rx", 4)
        .attr("class", "fill-chart-2/10 pointer-events-none");
    focusLayer
        .append("line")
        .attr("y1", bounds.plotTop)
        .attr("y2", bounds.plotBottom)
        .attr("class", "stroke-chart-2 stroke-[1.5] pointer-events-none");
    const svgElement = svg.node();
    if (!svgElement) {
        return;
    }
    svg.append("rect")
        .attr("x", bounds.plotLeft)
        .attr("y", bounds.plotTop)
        .attr("width", bounds.plotRight - bounds.plotLeft)
        .attr("height", bounds.plotBottom - bounds.plotTop)
        .attr("fill", "transparent")
        .attr("class", "pointer-events-all cursor-crosshair")
        .on("pointermove", (event) => {
            const [x] = pointer(event, svgElement);
            const nearest = categories.reduce((best, category) => {
                const position = categoryScale(category);
                const bestPosition = categoryScale(best);
                return position !== undefined &&
                    bestPosition !== undefined &&
                    Math.abs(position - x) < Math.abs(bestPosition - x)
                    ? category
                    : best;
            }, categories[0] ?? "");
            const position = categoryScale(nearest);
            if (position === undefined) {
                return;
            }
            focusLayer.attr("display", null);
            focusLayer.select("rect").attr("x", position - 13);
            focusLayer.select("line").attr("x1", position).attr("x2", position);
            onCategory(nearest);
        })
        .on("pointerleave", () => {
            focusLayer.attr("display", "none");
            onClear();
        });
}
