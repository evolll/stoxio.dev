import { renderBarPlot } from "./barRenderer";
import type { PlotRenderContext } from "./types";
export function renderHistogram(context: PlotRenderContext): void {
    renderBarPlot({
        ...context,
        node: {
            ...context.node,
            mark: "bar",
            orientation: "vertical",
        },
    });
}
