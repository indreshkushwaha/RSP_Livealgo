import { cn } from '@/utils/cn'
import type { ReactNode } from 'react'

/**
 * Card — surface container used throughout the trading UI.
 *
 * Composes:
 *   <Card>          — outer surface (bg-surface-900 + border)
 *   <Card.Header>   — optional title row
 *   <Card.Body>     — padded content area
 *
 * Mobile: full-width, rounded-xl
 * Desktop: same — trading cards don't need side gutters
 */

interface CardProps {
  children: ReactNode
  className?: string
}

export function Card({ children, className }: CardProps) {
  return (
    <div className={cn('bg-surface-900 border border-slate-800 rounded-xl', className)}>
      {children}
    </div>
  )
}

interface CardHeaderProps {
  title: string
  subtitle?: string
  action?: ReactNode
  className?: string
}

Card.Header = function CardHeader({ title, subtitle, action, className }: CardHeaderProps) {
  return (
    <div className={cn(
      'flex items-center justify-between px-4 py-3 border-b border-slate-800',
      className,
    )}>
      <div>
        <h2 className="text-sm font-semibold text-slate-100">{title}</h2>
        {subtitle && <p className="text-xs text-slate-500 mt-0.5">{subtitle}</p>}
      </div>
      {action && <div className="flex-shrink-0">{action}</div>}
    </div>
  )
}

interface CardBodyProps {
  children: ReactNode
  className?: string
}

Card.Body = function CardBody({ children, className }: CardBodyProps) {
  return (
    <div className={cn('p-4', className)}>
      {children}
    </div>
  )
}
