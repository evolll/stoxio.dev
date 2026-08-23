import { renderScatter } from "./scatterRenderer";
import type { PlotRenderContext } from "./types";

export function renderQuadrant(context: PlotRenderContext): void {
    renderScatter(context);
}
