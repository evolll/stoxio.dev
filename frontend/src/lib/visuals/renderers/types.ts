import type { RenderablePlotNode } from "./plotModel";
import type { VisualPlotNode } from "../types";

export interface PlotRenderContext {
    container: HTMLElement;
    node: RenderablePlotNode;
    width: number;
    locale: string;
    ariaLabel: string;
    unavailableLabel: string;
    onReadout: (readout: string | null) => void;
}

export interface VisualPlotRenderContext extends Omit<PlotRenderContext, "node"> {
    node: VisualPlotNode;
    unavailableLabel: string;
}
