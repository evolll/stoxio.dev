import type { VisualAppearanceStyle, VisualDatum } from "../types";
import type { RenderablePlotNode } from "./plotModel";
import type { PlotSvg } from "./svg";

let patternSequence = 0;

export interface AppearancePatterns {
    hatched: string;
    dotted: string;
}

export function appearanceFor(node: RenderablePlotNode, datum?: VisualDatum): VisualAppearanceStyle {
    if (!node.appearance) {
        return "solid";
    }
    if (typeof node.appearance === "string") {
        return node.appearance;
    }
    const value = datum?.[node.appearance.field];
    return value === null || value === undefined ? "solid" : (node.appearance.styles[String(value)] ?? "solid");
}

export function appearanceValueFor(node: RenderablePlotNode, datum?: VisualDatum): string | null {
    if (!node.appearance || typeof node.appearance === "string") {
        return null;
    }
    const value = datum?.[node.appearance.field];
    return value === null || value === undefined ? null : String(value);
}

export function appearanceDasharray(style: VisualAppearanceStyle): string | null {
    if (style === "dashed" || style === "hatched") {
        return "7 5";
    }
    if (style === "dotted") {
        return "2 4";
    }
    return null;
}

export function appearanceOpacity(style: VisualAppearanceStyle): number {
    return style === "muted" ? 0.38 : 1;
}

export function createAppearancePatterns(svg: PlotSvg): AppearancePatterns {
    const sequence = patternSequence++;
    const hatched = `visual-hatched-${sequence}`;
    const dotted = `visual-dotted-${sequence}`;
    const definitions = svg.append("defs");
    const hatchPattern = definitions
        .append("pattern")
        .attr("id", hatched)
        .attr("width", 8)
        .attr("height", 8)
        .attr("patternUnits", "userSpaceOnUse")
        .attr("patternTransform", "rotate(35)");
    hatchPattern
        .append("line")
        .attr("x1", 0)
        .attr("x2", 0)
        .attr("y1", 0)
        .attr("y2", 8)
        .attr("stroke", "var(--primary)")
        .attr("stroke-width", 2)
        .attr("stroke-opacity", 0.75);
    const dotPattern = definitions
        .append("pattern")
        .attr("id", dotted)
        .attr("width", 7)
        .attr("height", 7)
        .attr("patternUnits", "userSpaceOnUse");
    dotPattern
        .append("circle")
        .attr("cx", 2)
        .attr("cy", 2)
        .attr("r", 1.3)
        .attr("fill", "var(--primary)")
        .attr("fill-opacity", 0.75);
    return { hatched, dotted };
}
