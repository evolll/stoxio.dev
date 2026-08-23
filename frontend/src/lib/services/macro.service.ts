import { apiGet } from "../api";
import type { MacroDataPoint } from "../types";

/**
 * Macro endpoints are scoped by an explicit region (CN, US, ...): the same indicator is served for
 * more than one region, so every call names the region it wants.
 */
export const macroApi = {
    latest: (region: string) => apiGet<MacroDataPoint[]>(`/macro/${region}`),
    indicator: (region: string, name: string) => apiGet<MacroDataPoint>(`/macro/${region}/indicators/${name}`),
    indicatorHistory: (region: string, name: string, limit = 60) =>
        apiGet<MacroDataPoint[]>(`/macro/${region}/indicators/${name}/history?limit=${limit}`),
};
