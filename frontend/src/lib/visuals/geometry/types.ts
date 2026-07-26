import type {ScaleBand, ScaleContinuousNumeric, ScaleLinear, ScalePoint} from 'd3-scale'
import type {VisualDatum, VisualPlotNode, VisualPointAnnotation} from '../types'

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
  annotation?: VisualPointAnnotation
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
  valueScale: ScaleContinuousNumeric<number, number>
  marks: BarMarkGeometry[]
}

export interface LinePointGeometry {
  key: string
  category: string
  series: string
  value: number
  datum: VisualDatum
  annotation?: VisualPointAnnotation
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
  categoryScale: ScalePoint<string> | ScaleLinear<number, number>
  categoryPosition: (category: string) => number | undefined
  categoryIsNumeric: boolean
  valueScale: ScaleContinuousNumeric<number, number>
  series: LineSeriesGeometry[]
  points: LinePointGeometry[]
}
