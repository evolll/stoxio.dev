import type {ScaleBand, ScaleLinear, ScalePoint} from 'd3-scale'
import type {VisualDatum, VisualPlotNode} from '../types'

export interface PlotBounds {
  width: number
  height: number
  plotLeft: number
  plotRight: number
  plotTop: number
  plotBottom: number
}

export interface BarMarkGeometry {
  key: string
  category: string
  series: string
  value: number
  datum: VisualDatum
  highlighted: boolean
  x: number
  y: number
  width: number
  height: number
  hitX: number
  hitY: number
  hitWidth: number
  hitHeight: number
}

export interface BarGeometry extends PlotBounds {
  orientation: VisualPlotNode['orientation']
  categoryScale: ScaleBand<string>
  valueScale: ScaleLinear<number, number>
  marks: BarMarkGeometry[]
}

export interface LinePointGeometry {
  key: string
  category: string
  series: string
  value: number
  datum: VisualDatum
  highlighted: boolean
  x: number
  y: number
}

export interface LineSeriesGeometry {
  key: string
  label: string
  path: string
  points: LinePointGeometry[]
}

export interface LineGeometry extends PlotBounds {
  categoryScale: ScalePoint<string>
  valueScale: ScaleLinear<number, number>
  series: LineSeriesGeometry[]
  points: LinePointGeometry[]
}
