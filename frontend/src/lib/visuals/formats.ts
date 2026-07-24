import type {VisualDataValue, VisualFormat} from './types'

export function formatVisualValue(
  value: VisualDataValue,
  format: VisualFormat | undefined,
  locale: string,
): string {
  if (typeof value === 'string') {
    return value
  }
  switch (format) {
    case 'number-0':
      return numberFormatter(locale, 0).format(value)
    case 'number-1':
      return numberFormatter(locale, 1).format(value)
    case 'percent-0':
      return `${numberFormatter(locale, 0).format(value)}%`
    case 'percent-1':
      return `${numberFormatter(locale, 1).format(value)}%`
    case 'compact-number':
      return new Intl.NumberFormat(locale, {notation: 'compact', maximumFractionDigits: 1}).format(value)
    case 'currency-cny':
      return currencyFormatter(locale, 'CNY').format(value)
    case 'currency-usd':
      return currencyFormatter(locale, 'USD').format(value)
    default:
      return numberFormatter(locale, Number.isInteger(value) ? 0 : 1).format(value)
  }
}

function numberFormatter(locale: string, fractionDigits: number): Intl.NumberFormat {
  return new Intl.NumberFormat(locale, {
    minimumFractionDigits: fractionDigits,
    maximumFractionDigits: fractionDigits,
  })
}

function currencyFormatter(locale: string, currency: 'CNY' | 'USD'): Intl.NumberFormat {
  return new Intl.NumberFormat(locale, {
    style: 'currency',
    currency,
    maximumFractionDigits: 1,
  })
}
