import { axisBottom, axisLeft, axisTop } from "d3-axis";
import { buildBarGeometry } from "../geometry/barGeometry";
import { truncateLabel } from "../geometry/shared";
import type { BarMarkGeometry } from "../geometry/types";
import { renderPlotAnnotations, renderPointAnnotationLabels } from "./annotations";
import { formatBarLabel, formatMarkReadout } from "./format";
import { renderPlotLegend } from "./legend";
import { createPlotSvg, styleCategoryAxis, styleValueAxis } from "./svg";
import { createPlotSeriesTheme, plotAnnotationTheme, PLOT_THEME } from "./theme";
import type { PlotRenderContext } from "./types";
import {
    appearanceDasharray,
    appearanceFor,
    appearanceOpacity,
    appearanceValueFor,
    createAppearancePatterns,
} from "./appearance";

export function renderBarPlot(context: PlotRenderContext): void {
    const { node, width, locale, onReadout } = context;
    const geometry = buildBarGeometry(node, width);
    const svg = createPlotSvg(context.container, geometry.width, geometry.height, context.ariaLabel);
    const patterns = createAppearancePatterns(svg);
    const seriesTheme = createPlotSeriesTheme(node);

    if (geometry.orientation === "horizontal") {
        const valueAxis = svg
            .append("g")
            .attr("transform", `translate(0,${geometry.plotTop})`)
            .call(
                axisTop(geometry.valueScale)
                    .ticks(5)
                    .tickSize(-(geometry.plotBottom - geometry.plotTop))
                    .tickPadding(8),
            );
        styleValueAxis(valueAxis);

        const categoryAxis = svg
            .append("g")
            .attr("transform", `translate(${geometry.plotLeft},0)`)
            .call(
                axisLeft(geometry.categoryScale)
                    .tickSize(0)
                    .tickPadding(10)
                    .tickFormat((value) => truncateLabel(String(value), width < 480 ? 7 : 16)),
            );
        styleCategoryAxis(categoryAxis);
    } else {
        const valueAxis = svg
            .append("g")
            .attr("transform", `translate(${geometry.plotLeft},0)`)
            .call(
                axisLeft(geometry.valueScale)
                    .ticks(5)
                    .tickSize(-(geometry.plotRight - geometry.plotLeft))
                    .tickPadding(9),
            );
        styleValueAxis(valueAxis);

        const categoryAxis = svg
            .append("g")
            .attr("transform", `translate(0,${geometry.plotBottom})`)
            .call(
                axisBottom(geometry.categoryScale)
                    .tickSize(0)
                    .tickPadding(12)
                    .tickFormat((value) => truncateLabel(String(value), width < 480 ? 6 : 10)),
            );
        styleCategoryAxis(categoryAxis);
    }

    renderPlotAnnotations({
        svg,
        node,
        ...geometry,
        valueAxis: geometry.orientation === "horizontal" ? "x" : "y",
        valuePosition: (value) => geometry.valueScale(value),
        categoryPosition: (category) => {
            const position = geometry.categoryScale(String(category));
            return position === undefined ? undefined : position + geometry.categoryScale.bandwidth() / 2;
        },
    });

    const marks = svg
        .append("g")
        .selectAll<SVGGElement, BarMarkGeometry>("g")
        .data(geometry.marks, (mark) => mark.key)
        .join("g")
        .attr("role", "graphics-symbol")
        .attr("aria-label", (mark) => formatMarkReadout(node, mark, locale))
        .attr("class", (mark) =>
            [
                "outline-none transition-opacity motion-reduce:transition-none",
                mark.annotation
                    ? plotAnnotationTheme(mark.annotation.tone).textClass
                    : seriesTheme(mark.series).textClass,
            ].join(" "),
        );

    const hitAreas = marks
        .append("rect")
        .attr("data-visual-bar-hit", "")
        .attr("x", (mark) => mark.hitX)
        .attr("y", (mark) => mark.hitY)
        .attr("width", (mark) => mark.hitWidth)
        .attr("height", (mark) => mark.hitHeight)
        .attr("rx", 4)
        .attr("fill", "transparent")
        .attr("class", "pointer-events-all");

    marks
        .append("rect")
        .attr("x", (mark) => mark.x)
        .attr("y", (mark) => mark.y)
        .attr("width", (mark) => mark.width)
        .attr("height", (mark) => mark.height)
        .attr("rx", 3)
        .attr("fill", (mark) => {
            const style = appearanceFor(node, mark.datum);
            if (style === "outline") {
                return "none";
            }
            if (style === "hatched" || style === "dashed") {
                return `url(#${patterns.hatched})`;
            }
            return style === "dotted" ? `url(#${patterns.dotted})` : "currentColor";
        })
        .attr("fill-opacity", (mark) => {
            const style = appearanceFor(node, mark.datum);
            return appearanceOpacity(style);
        })
        .attr("stroke", "currentColor")
        .attr("stroke-width", (mark) => (appearanceFor(node, mark.datum) === "solid" ? 0 : 1.5))
        .attr("stroke-dasharray", (mark) => appearanceDasharray(appearanceFor(node, mark.datum)))
        .attr("data-appearance-value", (mark) => appearanceValueFor(node, mark.datum))
        .attr("class", "pointer-events-none");

    marks
        .append("text")
        .attr("x", (mark) =>
            geometry.orientation === "horizontal" ? mark.x + mark.width + 8 : mark.x + mark.width / 2,
        )
        .attr("y", (mark) => (geometry.orientation === "horizontal" ? mark.y + mark.height / 2 + 4 : mark.y - 8))
        .attr("text-anchor", geometry.orientation === "horizontal" ? "start" : "middle")
        .attr("fill", PLOT_THEME.foreground)
        .attr("font-family", "inherit")
        .attr("font-size", 11)
        .attr("font-weight", 500)
        .attr("class", "pointer-events-none tabular-nums")
        .text((mark) => formatBarLabel(node, mark, locale));

    renderPointAnnotationLabels(svg, geometry.marks, {
        x: (mark) => (geometry.orientation === "horizontal" ? mark.x + mark.width + 8 : mark.x + mark.width / 2),
        y: (mark) => (geometry.orientation === "horizontal" ? mark.y + mark.height / 2 - 7 : Math.max(12, mark.y - 22)),
        textAnchor: geometry.orientation === "horizontal" ? "start" : "middle",
    });

    renderPlotLegend({
        container: context.container,
        node,
        backgroundClass: (series) => seriesTheme(series).backgroundClass,
        onActivate: (series) => {
            dimMarks("opacity-25", (mark) => mark.series === series);
        },
        onClear: () => {
            clearMarkOpacity();
        },
    });

    function activate(mark: BarMarkGeometry): void {
        dimMarks("opacity-30", (candidate) => candidate.key === mark.key);
        hitAreas
            .attr("fill", (candidate) => (candidate.key === mark.key ? PLOT_THEME.muted : "transparent"))
            .attr("fill-opacity", (candidate) => (candidate.key === mark.key ? 0.45 : 0));
        onReadout(formatMarkReadout(node, mark, locale));
    }

    function clear(): void {
        clearMarkOpacity();
        hitAreas.attr("fill", "transparent").attr("fill-opacity", 0);
        onReadout(null);
    }

    function dimMarks(inactiveClass: "opacity-25" | "opacity-30", active: (mark: BarMarkGeometry) => boolean): void {
        clearMarkOpacity();
        marks.classed(inactiveClass, (mark) => !active(mark));
    }

    function clearMarkOpacity(): void {
        marks.classed("opacity-25", false).classed("opacity-30", false);
    }

    marks.on("pointerenter", (_event, mark) => activate(mark)).on("pointerleave", clear);
}
