import { axisBottom, axisLeft } from "d3-axis";
import { pointer, select } from "d3-selection";
import { curveStepAfter, line } from "d3-shape";
import { buildLineGeometry, nearestLineCategory } from "../geometry/lineGeometry";
import { truncateLabel } from "../geometry/shared";
import type { LinePointGeometry, LineSeriesGeometry } from "../geometry/types";
import { renderPlotAnnotations, renderPointAnnotationLabels } from "./annotations";
import { formatLineReadout, formatPlotValue } from "./format";
import { renderPlotLegend } from "./legend";
import { createPlotSvg, styleCategoryAxis, styleValueAxis } from "./svg";
import { createPlotSeriesTheme, plotAnnotationTheme, PLOT_THEME } from "./theme";
import type { PlotRenderContext } from "./types";
import { appearanceDasharray, appearanceFor, appearanceOpacity, appearanceValueFor } from "./appearance";

export function renderLinePlot(context: PlotRenderContext): void {
    const { node, width, locale, onReadout } = context;
    const geometry = buildLineGeometry(node, width);
    const svg = createPlotSvg(context.container, geometry.width, geometry.height, context.ariaLabel);
    const seriesTheme = createPlotSeriesTheme(node);
    const svgElement = svg.node();
    if (!svgElement) {
        return;
    }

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
            (geometry.categoryIsNumeric
                ? axisBottom(geometry.categoryScale as never).ticks(Math.min(8, Math.max(4, Math.floor(width / 100))))
                : axisBottom(geometry.categoryScale as never)
                      .tickSize(0)
                      .tickPadding(12)
            ).tickFormat((value) =>
                truncateLabel(formatCategoryTick(value, geometry.dimensionKind, locale), width < 480 ? 8 : 12),
            ),
        );
    styleCategoryAxis(categoryAxis);

    renderPlotAnnotations({
        svg,
        node,
        ...geometry,
        valueAxis: "y",
        valuePosition: (value) => geometry.valueScale(value),
        categoryPosition: (category) => geometry.categoryPosition(String(category)),
    });

    const focusLayer = svg.append("g").attr("display", "none");
    focusLayer
        .append("rect")
        .attr("data-visual-focus-band", "")
        .attr("y", geometry.plotTop)
        .attr("width", 24)
        .attr("height", geometry.plotBottom - geometry.plotTop)
        .attr("rx", 4)
        .attr("fill", PLOT_THEME.focus)
        .attr("fill-opacity", 0.1);
    focusLayer
        .append("line")
        .attr("y1", geometry.plotTop)
        .attr("y2", geometry.plotBottom)
        .attr("stroke", PLOT_THEME.focus)
        .attr("stroke-opacity", 0.5);

    const seriesGroups = svg
        .append("g")
        .selectAll<SVGGElement, LineSeriesGeometry>("g")
        .data(geometry.series, (series) => series.key)
        .join("g")
        .attr(
            "class",
            (series) => `transition-opacity motion-reduce:transition-none ${seriesTheme(series.label).textClass}`,
        );

    seriesGroups.each(function (series) {
        const group = select(this);
        const segments = appearanceSegments(series.points, node);
        group
            .selectAll<SVGPathElement, AppearanceSegment>("path[data-appearance-segment]")
            .data(segments)
            .join("path")
            .attr("data-appearance-segment", "")
            .attr("d", (segment) => segment.path)
            .attr("fill", "none")
            .attr("stroke", "currentColor")
            .attr("stroke-width", 2.5)
            .attr(
                "stroke-dasharray",
                (segment) => appearanceDasharray(segment.style) ?? seriesTheme(series.label).dasharray ?? null,
            )
            .attr("opacity", (segment) => appearanceOpacity(segment.style))
            .attr("data-appearance-value", (segment) => segment.value);
    });
    seriesGroups
        .selectAll("path[data-appearance-segment]")
        .attr("fill", "none")
        .attr("stroke", "currentColor")
        .attr("stroke-width", 2.5);

    const circles = seriesGroups
        .selectAll<SVGCircleElement, LinePointGeometry>("circle")
        .data(
            (series) => series.points.filter((point) => Number.isFinite(point.value)),
            (point) => point.key,
        )
        .join("circle")
        .attr("cx", (point) => point.x)
        .attr("cy", (point) => point.y)
        .attr("r", 3.5)
        .attr("fill", (point) => (point.annotation ? "currentColor" : PLOT_THEME.background))
        .attr("stroke", "currentColor")
        .attr("stroke-width", 2)
        .attr("role", "graphics-symbol")
        .attr("class", (point) =>
            [
                "outline-none transition-all duration-150 motion-reduce:transition-none",
                point.annotation ? plotAnnotationTheme(point.annotation.tone).textClass : "",
            ].join(" "),
        );

    renderPointAnnotationLabels(svg, geometry.points, {
        x: (point) => point.x + 8,
        y: (point) => Math.max(12, point.y - 9),
    });

    seriesGroups.each(function (series, seriesIndex) {
        const lastPoint = [...series.points].reverse().find((point) => Number.isFinite(point.value));
        if (!lastPoint) {
            return;
        }
        const label = series.label ? `${series.label} ` : "";
        const group = seriesGroups.filter((candidate) => candidate.key === series.key);
        group
            .append("text")
            .attr("x", lastPoint.x + 10)
            .attr("y", lastPoint.y + 4 + seriesIndex * 2)
            .attr("fill", PLOT_THEME.foreground)
            .attr("font-family", "inherit")
            .attr("font-size", 11)
            .attr("font-weight", 500)
            .attr("class", "tabular-nums")
            .text(`${label}${formatPlotValue(node, lastPoint.value, locale)}`);
    });

    renderPlotLegend({
        container: context.container,
        node,
        backgroundClass: (series) => seriesTheme(series).backgroundClass,
        onActivate: (series) => {
            seriesGroups.classed("opacity-25", (candidate) => candidate.label !== series);
        },
        onClear: () => {
            seriesGroups.classed("opacity-25", false);
        },
    });

    function activateCategory(category: string): void {
        const points = geometry.points.filter((point) => point.category === category);
        const x = points[0]?.x;
        if (x === undefined) {
            return;
        }
        focusLayer.attr("display", null);
        focusLayer.select("rect").attr("x", x - 12);
        focusLayer.select("line").attr("x1", x).attr("x2", x);
        circles.attr("r", (point) => (point.category === category ? 5 : 3.5));
        onReadout(formatLineReadout(node, category, points, locale));
    }

    function clear(): void {
        focusLayer.attr("display", "none");
        circles.attr("r", 3.5);
        onReadout(null);
    }

    circles
        .attr("aria-label", (point) => formatLineReadout(node, point.category, [point], locale))
        .on("pointerenter", (_event, point) => activateCategory(point.category))
        .on("pointerleave", clear);

    svg.append("rect")
        .attr("data-visual-line-hit", "")
        .attr("x", geometry.plotLeft)
        .attr("y", geometry.plotTop)
        .attr("width", geometry.plotRight - geometry.plotLeft)
        .attr("height", geometry.plotBottom - geometry.plotTop)
        .attr("fill", "transparent")
        .attr("class", "pointer-events-all cursor-crosshair")
        .on("pointermove", (event) => {
            const [x] = pointer(event, svgElement);
            const category = nearestLineCategory(geometry, x);
            if (category) {
                activateCategory(category);
            }
        })
        .on("pointerleave", clear);
}

interface AppearanceSegment {
    style: ReturnType<typeof appearanceFor>;
    value: string | null;
    path: string;
}

function appearanceSegments(points: LinePointGeometry[], node: PlotRenderContext["node"]): AppearanceSegment[] {
    const segments: Array<{
        style: ReturnType<typeof appearanceFor>;
        value: string | null;
        points: LinePointGeometry[];
    }> = [];
    for (const point of points) {
        const style = appearanceFor(node, point.datum);
        const value = appearanceValueFor(node, point.datum);
        const current = segments[segments.length - 1];
        if (!current || current.style !== style || current.value !== value || !Number.isFinite(point.value)) {
            const boundary =
                current && Number.isFinite(point.value) ? current.points[current.points.length - 1] : undefined;
            segments.push({ style, value, points: boundary ? [boundary, point] : [point] });
        } else {
            current.points.push(point);
        }
    }
    const generator = line<LinePointGeometry>()
        .defined((point) => Number.isFinite(point.value))
        .x((point) => point.x)
        .y((point) => point.y);
    if (node.curve === "step") {
        generator.curve(curveStepAfter);
    }
    return segments
        .map((segment) => ({ style: segment.style, value: segment.value, path: generator(segment.points) ?? "" }))
        .filter((segment) => segment.path.length > 0);
}

function formatCategoryTick(value: unknown, kind: "discrete" | "continuous" | "temporal", locale: string): string {
    if (kind === "discrete") {
        return String(value);
    }
    if (kind === "temporal") {
        const date = value instanceof Date ? value : new Date(String(value));
        return Number.isFinite(date.getTime())
            ? new Intl.DateTimeFormat(locale, { year: "numeric", month: "short" }).format(date)
            : String(value);
    }
    const number = Number(value);
    return Number.isInteger(number) ? String(number) : number.toFixed(2);
}
