import { select, type Selection } from "d3-selection";
import { PLOT_THEME } from "./theme";

export type PlotSvg = Selection<SVGSVGElement, unknown, null, undefined>;
type PlotAxis = Selection<SVGGElement, unknown, null, undefined>;

export function createPlotSvg(container: HTMLElement, width: number, height: number, ariaLabel: string): PlotSvg {
    return select(container)
        .append("svg")
        .attr("viewBox", `0 0 ${width} ${height}`)
        .attr("width", width)
        .attr("height", height)
        .attr("role", "img")
        .attr("aria-label", ariaLabel)
        .attr("data-visual-svg", "true")
        .attr("class", "block h-auto w-full touch-none overflow-visible");
}

export function styleValueAxis(axis: PlotAxis): void {
    axis.select(".domain").remove();
    axis.selectAll<SVGLineElement, unknown>(".tick line").attr("stroke", PLOT_THEME.border).attr("stroke-opacity", 0.7);
    styleAxisText(axis);
}

export function styleCategoryAxis(axis: PlotAxis): void {
    axis.select(".domain").remove();
    axis.selectAll(".tick line").remove();
    styleAxisText(axis);
}

export function clearPlot(container: HTMLElement): void {
    select(container).selectAll("*").remove();
}

function styleAxisText(axis: PlotAxis): void {
    axis.selectAll<SVGTextElement, unknown>(".tick text")
        .attr("fill", PLOT_THEME.mutedForeground)
        .attr("font-family", "inherit")
        .attr("font-size", 11);
}
