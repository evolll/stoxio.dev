import type { VisualTone } from "../types";
import type { RenderablePlotNode as VisualPlotNode } from "./plotModel";

export const PLOT_THEME = {
    background: "var(--background)",
    foreground: "var(--foreground)",
    muted: "var(--muted)",
    mutedForeground: "var(--muted-foreground)",
    border: "var(--border)",
    focus: "var(--primary)",
} as const;

export interface PlotSeriesTheme {
    textClass: string;
    backgroundClass: string;
    dasharray?: string;
}

export interface PlotAnnotationTheme {
    textClass: string;
    fillClass: string;
    surfaceClass: string;
    strokeClass: string;
}

const PLOT_SERIES_THEMES: readonly PlotSeriesTheme[] = [
    // Hue order and line patterns keep adjacent series distinguishable without relying on color alone.
    { textClass: "text-chart-2", backgroundClass: "bg-chart-2", dasharray: "none" },
    { textClass: "text-chart-3", backgroundClass: "bg-chart-3", dasharray: "7 3" },
    { textClass: "text-chart-4", backgroundClass: "bg-chart-4", dasharray: "2 2" },
    { textClass: "text-chart-5", backgroundClass: "bg-chart-5", dasharray: "9 3 2 3" },
    { textClass: "text-chart-1", backgroundClass: "bg-chart-1", dasharray: "4 2" },
];

const BRAND_SERIES_THEME: PlotSeriesTheme = {
    textClass: "text-chart-1",
    backgroundClass: "bg-chart-1",
    dasharray: "none",
};

const PLOT_ANNOTATION_THEMES: Record<VisualTone, PlotAnnotationTheme> = {
    neutral: {
        textClass: "text-muted-foreground",
        fillClass: "fill-muted-foreground",
        surfaceClass: "fill-muted",
        strokeClass: "stroke-muted-foreground",
    },
    primary: {
        textClass: "text-primary",
        fillClass: "fill-primary",
        surfaceClass: "fill-primary/10",
        strokeClass: "stroke-primary",
    },
    info: {
        textClass: "text-chart-2",
        fillClass: "fill-chart-2",
        surfaceClass: "fill-chart-2/10",
        strokeClass: "stroke-chart-2",
    },
    success: {
        textClass: "text-chart-3",
        fillClass: "fill-chart-3",
        surfaceClass: "fill-chart-3/10",
        strokeClass: "stroke-chart-3",
    },
    warning: {
        textClass: "text-chart-4",
        fillClass: "fill-chart-4",
        surfaceClass: "fill-chart-4/10",
        strokeClass: "stroke-chart-4",
    },
    danger: {
        textClass: "text-destructive",
        fillClass: "fill-destructive",
        surfaceClass: "fill-destructive/10",
        strokeClass: "stroke-destructive",
    },
};

export function createPlotSeriesTheme(node: VisualPlotNode): (series: string) => PlotSeriesTheme {
    const field = node.encoding.series?.field;
    const allSeries = Array.from(new Set(node.data.map((datum) => (field ? String(datum[field]) : ""))));
    return createPlotColorTheme(allSeries);
}

export function createPlotColorTheme(keys: string[]): (key: string) => PlotSeriesTheme {
    if (keys.length <= 1) {
        return () => BRAND_SERIES_THEME;
    }
    const themes = new Map(keys.map((key, index) => [key, PLOT_SERIES_THEMES[index % PLOT_SERIES_THEMES.length]]));
    return (key) => themes.get(key) ?? PLOT_SERIES_THEMES[0]!;
}

export function plotAnnotationTheme(tone: VisualTone): PlotAnnotationTheme {
    return PLOT_ANNOTATION_THEMES[tone];
}
