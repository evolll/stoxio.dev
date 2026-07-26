import type {VisualCurrency, VisualDataValue, VisualFormat} from './types'

export function formatVisualValue(
  value: VisualDataValue,
  format: VisualFormat | undefined,
  locale: string,
  currency: VisualCurrency = 'CNY',
): string {
  if (typeof value === 'string') {
    return value
  }
  switch (format) {
    case 'number':
      return numberFormatter(locale).format(value)
    case 'percent':
      return percentFormatter(locale).format(value)
    case 'compact':
      return new Intl.NumberFormat(locale, {notation: 'compact', maximumFractionDigits: 1}).format(value)
    case 'currency':
      return currencyFormatter(locale, currency).format(value)
    default:
      return numberFormatter(locale).format(value)
  }
}

function numberFormatter(locale: string): Intl.NumberFormat {
  return new Intl.NumberFormat(locale, {
    maximumFractionDigits: 2,
  })
}

function percentFormatter(locale: string): Intl.NumberFormat {
  return new Intl.NumberFormat(locale, {
    style: 'percent',
    maximumFractionDigits: 1,
  })
}

function currencyFormatter(locale: string, currency: VisualCurrency): Intl.NumberFormat {
  return new Intl.NumberFormat(locale, {
    style: 'currency',
    currency,
  })
}
