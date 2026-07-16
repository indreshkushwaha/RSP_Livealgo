/**
 * formatPnl — formats a P&L number for display.
 * Returns a string with sign and 2 decimal places.
 * Example: 1234.56 → "+₹1,234.56"
 *          -500    → "-₹500.00"
 */
export function formatPnl(value: number | string | null | undefined): string {
  if (value === null || value === undefined) return '—'
  const num = typeof value === 'string' ? parseFloat(value) : value
  if (isNaN(num)) return '—'
  const abs = Math.abs(num).toLocaleString('en-IN', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  })
  return `${num >= 0 ? '+' : '-'}₹${abs}`
}

/**
 * formatPercent — formats a percentage value for display.
 * Returns a string with sign and 2 decimal places.
 * Example: 12.345 → "+12.34%"
 *          -5     → "-5.00%"
 */
export function formatPercent(value: number | null | undefined): string {
  if (value === null || value === undefined || isNaN(value)) return '—'
  return `${value >= 0 ? '+' : '-'}${Math.abs(value).toFixed(2)}%`
}

/**
 * formatPrice — formats an option price.
 * Example: "123.45" → "₹123.45"
 */
export function formatPrice(value: number | string | null | undefined): string {
  if (value === null || value === undefined) return '—'
  const num = typeof value === 'string' ? parseFloat(value) : value
  if (isNaN(num)) return '—'
  return `₹${num.toLocaleString('en-IN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`
}

/**
 * formatDate — formats an ISO timestamp for display.
 * Example: "2024-06-07T10:32:00Z" → "07 Jun 10:32:00"
 */
export function formatDateTime(isoString: string | null | undefined): string {
  if (!isoString) return '—'
  const d = new Date(isoString)
  return d.toLocaleString('en-IN', {
    day: '2-digit', month: 'short',
    hour: '2-digit', minute: '2-digit', second: '2-digit',
    hour12: false, timeZone: 'Asia/Kolkata',
  })
}

/** Formats just the time portion — used in live tick displays. */
export function formatTime(isoString: string | null | undefined): string {
  if (!isoString) return '—'
  const d = new Date(isoString)
  return d.toLocaleTimeString('en-IN', {
    hour: '2-digit', minute: '2-digit', second: '2-digit',
    hour12: false, timeZone: 'Asia/Kolkata',
  })
}
