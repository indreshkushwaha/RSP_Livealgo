import type { ReactNode } from 'react'
import { cn } from '@/utils/cn'

/**
 * EmptyState — shown when a list has no items.
 * Used in RunsPage (no runs), order history (no orders), etc.
 *
 * Mobile: centered, generous vertical padding
 * Desktop: same — intentionally minimal
 */

interface EmptyStateProps {
  icon?: ReactNode
  title: string
  description?: string
  action?: ReactNode
  className?: string
}

export function EmptyState({ icon, title, description, action, className }: EmptyStateProps) {
  return (
    <div className={cn(
      'flex flex-col items-center justify-center text-center py-12 px-4',
      className,
    )}>
      {icon && (
        <div className="w-12 h-12 rounded-full bg-slate-800 flex items-center justify-center mb-4 text-slate-500">
          {icon}
        </div>
      )}
      <p className="text-sm font-medium text-slate-300">{title}</p>
      {description && (
        <p className="text-xs text-slate-500 mt-1 max-w-xs">{description}</p>
      )}
      {action && <div className="mt-4">{action}</div>}
    </div>
  )
}
