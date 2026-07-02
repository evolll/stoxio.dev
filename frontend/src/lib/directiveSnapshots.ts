import type {DirectiveSnapshot, TemporalDirectiveSnapshotData} from '@/lib/types'

export function temporalSnapshot(snapshot: DirectiveSnapshot | undefined): TemporalDirectiveSnapshotData | null {
  const data = snapshot?.data
  if (data?.mode !== 'AS_OF') {
    return null
  }
  return {
    ...data,
    asOfDate: localDateOfInstant(data.asOf) ?? data.asOfDate ?? dateOf(data.asOf),
  }
}

export function daysForPeriod(period: string, fallback = 30): number {
  switch ((period || '').toLowerCase()) {
    case '1w':
    case 'week':
      return 7
    case '1m':
    case 'month':
      return 30
    case '3m':
      return 90
    case '6m':
      return 180
    case '1y':
    case 'year':
    case 'all':
      return 365
    default:
      return fallback
  }
}

export function dateWindowEndingAt(endDate: string | undefined, days: number): { start: string; end: string } | null {
  const end = parseDate(endDate)
  if (!end) {
    return null
  }
  const start = new Date(end)
  start.setDate(start.getDate() - days)
  return {
    start: formatDate(start),
    end: formatDate(end),
  }
}

function dateOf(value: string): string {
  if (value.length < DATE_LENGTH) {
    return value
  }
  return value.slice(0, DATE_LENGTH)
}

function localDateOfInstant(value: string): string | null {
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) {
    return null
  }
  return formatDate(date)
}

function parseDate(value: string | undefined): Date | null {
  if (!value || value.length < DATE_LENGTH) {
    return null
  }
  const parts = value.slice(0, DATE_LENGTH).split('-')
  if (parts.length !== 3) {
    return null
  }
  const year = Number(parts[0])
  const month = Number(parts[1])
  const day = Number(parts[2])
  if (!Number.isInteger(year) || !Number.isInteger(month) || !Number.isInteger(day)) {
    return null
  }
  if (month < 1 || month > 12 || day < 1 || day > 31) {
    return null
  }
  const date = new Date(year, month - 1, day)
  if (date.getFullYear() !== year || date.getMonth() !== month - 1 || date.getDate() !== day) {
    return null
  }
  return date
}

function formatDate(date: Date): string {
  const year = date.getFullYear()
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}

const DATE_LENGTH = 10
