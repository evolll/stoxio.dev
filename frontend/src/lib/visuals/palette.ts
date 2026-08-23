import type { VisualTone } from "./types";

export interface VisualPalette {
    surface: string;
    fill: string;
    stroke: string;
    edge: string;
    style?: string;
}

const chartPalette: VisualPalette[] = [
    { surface: "fill-chart-1/15", fill: "fill-chart-1/70", stroke: "stroke-chart-1", edge: "stroke-chart-1" },
    { surface: "fill-chart-2/15", fill: "fill-chart-2/70", stroke: "stroke-chart-2", edge: "stroke-chart-2" },
    { surface: "fill-chart-3/15", fill: "fill-chart-3/70", stroke: "stroke-chart-3", edge: "stroke-chart-3" },
    { surface: "fill-chart-4/15", fill: "fill-chart-4/70", stroke: "stroke-chart-4", edge: "stroke-chart-4" },
    { surface: "fill-chart-5/15", fill: "fill-chart-5/70", stroke: "stroke-chart-5", edge: "stroke-chart-5" },
];

type PaletteFamily = readonly VisualPalette[];

const chartPaletteFamilies: readonly PaletteFamily[] = [
    [
        { surface: "fill-chart-1/16", fill: "fill-chart-1/75", stroke: "stroke-chart-1/90", edge: "stroke-chart-1/90" },
        { surface: "fill-chart-1/14", fill: "fill-chart-1/55", stroke: "stroke-chart-1/80", edge: "stroke-chart-1/80" },
        { surface: "fill-chart-1/12", fill: "fill-chart-1/40", stroke: "stroke-chart-1/70", edge: "stroke-chart-1/70" },
        { surface: "fill-chart-1/10", fill: "fill-chart-1/25", stroke: "stroke-chart-1/60", edge: "stroke-chart-1/60" },
    ],
    [
        { surface: "fill-chart-2/16", fill: "fill-chart-2/75", stroke: "stroke-chart-2/90", edge: "stroke-chart-2/90" },
        { surface: "fill-chart-2/14", fill: "fill-chart-2/55", stroke: "stroke-chart-2/80", edge: "stroke-chart-2/80" },
        { surface: "fill-chart-2/12", fill: "fill-chart-2/40", stroke: "stroke-chart-2/70", edge: "stroke-chart-2/70" },
        { surface: "fill-chart-2/10", fill: "fill-chart-2/25", stroke: "stroke-chart-2/60", edge: "stroke-chart-2/60" },
    ],
    [
        { surface: "fill-chart-3/16", fill: "fill-chart-3/75", stroke: "stroke-chart-3/90", edge: "stroke-chart-3/90" },
        { surface: "fill-chart-3/14", fill: "fill-chart-3/55", stroke: "stroke-chart-3/80", edge: "stroke-chart-3/80" },
        { surface: "fill-chart-3/12", fill: "fill-chart-3/40", stroke: "stroke-chart-3/70", edge: "stroke-chart-3/70" },
        { surface: "fill-chart-3/10", fill: "fill-chart-3/25", stroke: "stroke-chart-3/60", edge: "stroke-chart-3/60" },
    ],
    [
        { surface: "fill-chart-4/16", fill: "fill-chart-4/75", stroke: "stroke-chart-4/90", edge: "stroke-chart-4/90" },
        { surface: "fill-chart-4/14", fill: "fill-chart-4/55", stroke: "stroke-chart-4/80", edge: "stroke-chart-4/80" },
        { surface: "fill-chart-4/12", fill: "fill-chart-4/40", stroke: "stroke-chart-4/70", edge: "stroke-chart-4/70" },
        { surface: "fill-chart-4/10", fill: "fill-chart-4/25", stroke: "stroke-chart-4/60", edge: "stroke-chart-4/60" },
    ],
    [
        { surface: "fill-chart-5/16", fill: "fill-chart-5/75", stroke: "stroke-chart-5/90", edge: "stroke-chart-5/90" },
        { surface: "fill-chart-5/14", fill: "fill-chart-5/55", stroke: "stroke-chart-5/80", edge: "stroke-chart-5/80" },
        { surface: "fill-chart-5/12", fill: "fill-chart-5/40", stroke: "stroke-chart-5/70", edge: "stroke-chart-5/70" },
        { surface: "fill-chart-5/10", fill: "fill-chart-5/25", stroke: "stroke-chart-5/60", edge: "stroke-chart-5/60" },
    ],
];

const primaryPaletteFamily: PaletteFamily = [
    { surface: "fill-primary/16", fill: "fill-primary/75", stroke: "stroke-primary/90", edge: "stroke-primary/90" },
    { surface: "fill-primary/14", fill: "fill-primary/55", stroke: "stroke-primary/80", edge: "stroke-primary/80" },
    { surface: "fill-primary/12", fill: "fill-primary/40", stroke: "stroke-primary/70", edge: "stroke-primary/70" },
    { surface: "fill-primary/10", fill: "fill-primary/25", stroke: "stroke-primary/60", edge: "stroke-primary/60" },
];

const dangerPaletteFamily: PaletteFamily = [
    {
        surface: "fill-destructive/16",
        fill: "fill-destructive/75",
        stroke: "stroke-destructive/90",
        edge: "stroke-destructive/90",
    },
    {
        surface: "fill-destructive/14",
        fill: "fill-destructive/55",
        stroke: "stroke-destructive/80",
        edge: "stroke-destructive/80",
    },
    {
        surface: "fill-destructive/12",
        fill: "fill-destructive/40",
        stroke: "stroke-destructive/70",
        edge: "stroke-destructive/70",
    },
    {
        surface: "fill-destructive/10",
        fill: "fill-destructive/25",
        stroke: "stroke-destructive/60",
        edge: "stroke-destructive/60",
    },
];

const tonePalette: Record<Exclude<VisualTone, "neutral">, VisualPalette> = {
    primary: { surface: "fill-primary/15", fill: "fill-primary/70", stroke: "stroke-primary", edge: "stroke-primary" },
    info: chartPalette[1]!,
    success: chartPalette[2]!,
    warning: chartPalette[3]!,
    danger: {
        surface: "fill-destructive/15",
        fill: "fill-destructive/70",
        stroke: "stroke-destructive",
        edge: "stroke-destructive",
    },
};

const tonePaletteFamilies: Record<Exclude<VisualTone, "neutral">, PaletteFamily> = {
    primary: primaryPaletteFamily,
    info: chartPaletteFamilies[1]!,
    success: chartPaletteFamilies[2]!,
    warning: chartPaletteFamilies[3]!,
    danger: dangerPaletteFamily,
};

/** Returns a theme-aware palette token. Neutral values rotate through accessible chart colors. */
export function visualPalette(tone: VisualTone, index = 0): VisualPalette {
    if (tone !== "neutral") {
        return tonePalette[tone];
    }
    return chartPalette[Math.abs(index) % chartPalette.length]!;
}

/** Returns a related palette variation for hierarchical and graph-like visual structures. */
export function visualFamilyPalette(tone: VisualTone, familyIndex = 0, variantIndex = 0): VisualPalette {
    const family =
        tone === "neutral"
            ? chartPaletteFamilies[Math.abs(familyIndex) % chartPaletteFamilies.length]!
            : tonePaletteFamilies[tone];
    if (variantIndex < family.length) {
        return family[Math.max(0, variantIndex)]!;
    }
    return calculatedPalette(tone, familyIndex, variantIndex);
}

/** Returns the single non-semantic color used by diagrams without categorical encoding. */
export function visualMonotonePalette(): VisualPalette {
    return primaryPaletteFamily[1]!;
}

/** Returns inline custom properties for an automatically calculated color scale. */
export function visualPaletteStyle(palette: VisualPalette): string | null {
    return palette.style ?? null;
}

function calculatedPalette(tone: VisualTone, familyIndex: number, variantIndex: number): VisualPalette {
    const offset = variantIndex - 3;
    const baseColor = paletteColorVariable(tone, familyIndex);
    const surfaceStrength = Math.max(4, 10 - offset);
    const fillStrength = Math.max(10, 25 - offset * 2);
    const strokeStrength = Math.max(34, 60 - offset * 3);
    const edgeStrength = Math.max(42, 72 - offset * 3);
    return {
        surface: "fill-[var(--visual-surface)]",
        fill: "fill-[var(--visual-fill)]",
        stroke: "stroke-[var(--visual-stroke)]",
        edge: "stroke-[var(--visual-edge)]",
        style: `--visual-surface:${colorMix(baseColor, surfaceStrength)};--visual-fill:${colorMix(baseColor, fillStrength)};--visual-stroke:${colorMix(baseColor, strokeStrength)};--visual-edge:${colorMix(baseColor, edgeStrength)}`,
    };
}

function paletteColorVariable(tone: VisualTone, familyIndex: number): string {
    if (tone === "primary") {
        return "var(--primary)";
    }
    if (tone === "danger") {
        return "var(--destructive)";
    }
    if (tone === "info") {
        return "var(--chart-2)";
    }
    if (tone === "success") {
        return "var(--chart-3)";
    }
    if (tone === "warning") {
        return "var(--chart-4)";
    }
    return `var(--chart-${(Math.abs(familyIndex) % chartPaletteFamilies.length) + 1})`;
}

function colorMix(color: string, strength: number): string {
    return `color-mix(in oklab, ${color} ${strength}%, var(--background))`;
}
