import { axisLeft, axisTop } from "d3-axis";
import { createPlotSvg, styleCategoryAxis, styleValueAxis } from "./svg";

export interface HorizontalBounds {
    width: number;
    height: number;
    plotLeft: number;
    plotRight: number;
    plotTop: number;
    plotBottom: number;
}

export function horizontalBounds(width: number): HorizontalBounds {
    return {
        width,
        height: 300,
        plotLeft: width < 480 ? 94 : 132,
        plotRight: width - (width < 480 ? 24 : 34),
        plotTop: 28,
        plotBottom: 270,
    };
}

export function drawHorizontalAxes(
    svg: ReturnType<typeof createPlotSvg>,
    xScale: (value: number) => number,
    yScale: { (value: string): number | undefined; bandwidth: () => number },
    bounds: Pick<HorizontalBounds, "plotLeft" | "plotRight" | "plotTop" | "plotBottom">,
): void {
    const valueAxis = svg
        .append("g")
        .attr("transform", `translate(0,${bounds.plotTop})`)
        .call(
            axisTop(xScale as never)
                .ticks(5)
                .tickSize(-(bounds.plotBottom - bounds.plotTop))
                .tickPadding(8),
        );
    styleValueAxis(valueAxis);
    const categoryAxis = svg
        .append("g")
        .attr("transform", `translate(${bounds.plotLeft},0)`)
        .call(
            axisLeft(yScale as never)
                .tickSize(0)
                .tickPadding(10),
        );
    styleCategoryAxis(categoryAxis);
}
