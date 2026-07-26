import type {VisualTone} from './types'

export interface VisualPalette {
  surface: string
  fill: string
  stroke: string
  edge: string
}

const chartPalette: VisualPalette[] = [
  {surface: 'fill-chart-1/15', fill: 'fill-chart-1/70', stroke: 'stroke-chart-1', edge: 'stroke-chart-1'},
  {surface: 'fill-chart-2/15', fill: 'fill-chart-2/70', stroke: 'stroke-chart-2', edge: 'stroke-chart-2'},
  {surface: 'fill-chart-3/15', fill: 'fill-chart-3/70', stroke: 'stroke-chart-3', edge: 'stroke-chart-3'},
  {surface: 'fill-chart-4/15', fill: 'fill-chart-4/70', stroke: 'stroke-chart-4', edge: 'stroke-chart-4'},
  {surface: 'fill-chart-5/15', fill: 'fill-chart-5/70', stroke: 'stroke-chart-5', edge: 'stroke-chart-5'},
]

const tonePalette: Record<Exclude<VisualTone, 'neutral'>, VisualPalette> = {
  primary: {surface: 'fill-primary/15', fill: 'fill-primary/70', stroke: 'stroke-primary', edge: 'stroke-primary'},
  info: chartPalette[1]!,
  success: chartPalette[2]!,
  warning: chartPalette[3]!,
  danger: {surface: 'fill-destructive/15', fill: 'fill-destructive/70', stroke: 'stroke-destructive', edge: 'stroke-destructive'},
}

/** Returns a theme-aware palette token. Neutral values rotate through accessible chart colors. */
export function visualPalette(tone: VisualTone, index = 0): VisualPalette {
  if (tone !== 'neutral') {
    return tonePalette[tone]
  }
  return chartPalette[Math.abs(index) % chartPalette.length]!
}
