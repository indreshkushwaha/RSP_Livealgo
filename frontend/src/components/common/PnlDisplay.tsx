/**
 * PnlDisplay — shows a P&L number with colour coding.
 *
 * Positive P&L → green (profit)
 * Negative P&L → red (loss)
 * Zero / null   → neutral grey
 *
 * Used in: dashboard summary cards, run rows, leg rows.
 */

import { cn } from '@/utils/cn'
import { formatPnl } from '@/utils/format'

interface PnlDisplayProps {
  value: number | string | null | undefined
  className?: string
  size?: 'sm' | 'md' | 'lg'
}

const SIZES = {
  sm: 'text-sm font-mono',
  md: 'text-base font-mono font-semibold',
  lg: 'text-xl font-mono font-bold',
}

export function PnlDisplay({ value, className, size = 'md' }: PnlDisplayProps) {
  const num = value === null || value === undefined
    ? null
    : typeof value === 'string' ? parseFloat(value) : value

  const colourClass =
    num === null || isNaN(num) ? 'text-slate-600'
    : num > 0 ? 'text-green-600'
    : num < 0 ? 'text-red-600'
    : 'text-slate-600'

  return (
    <span className={cn(SIZES[size], colourClass, className)}>
      {formatPnl(value)}
    </span>
  )
}
