import type {VisualPlotNode} from '../types'

export const PLOT_THEME = {
  background: 'var(--background)',
  foreground: 'var(--foreground)',
  muted: 'var(--muted)',
  mutedForeground: 'var(--muted-foreground)',
  border: 'var(--border)',
  primary: 'var(--primary)',
  focus: 'var(--chart-2)',
  series: ['var(--chart-2)', 'var(--chart-3)', 'var(--chart-4)', 'var(--chart-5)', 'var(--primary)'],
} as const

export function createPlotSeriesColor(node: VisualPlotNode): (series: string) => string {
  const field = node.encoding.series?.field
  const allSeries = Array.from(new Set(node.data.map((datum) => field ? String(datum[field]) : '')))
  const colors = new Map(allSeries.map((series, index) => [
    series,
    PLOT_THEME.series[index % PLOT_THEME.series.length],
  ]))
  return (series) => colors.get(series) ?? PLOT_THEME.series[0]
}
