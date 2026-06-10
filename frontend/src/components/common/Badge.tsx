import { cn } from '@/utils/cn'
import type { RunStatus, LegStatus } from '@/types'

/**
 * Badge — status indicator pill.
 * Used in run tables, leg lists, and order history.
 *
 * Design: Tailwind utility classes map directly to status semantics.
 * Mobile: same size as desktop (small pill is readable on all screens).
 */

// ── Run status badge ─────────────────────────────────────────────────────

const RUN_STATUS_STYLES: Record<RunStatus, string> = {
  SCHEDULED:                    'bg-indigo-50 text-indigo-700 border border-indigo-200',
  ENTRY_IN_PROGRESS:            'bg-sky-50 text-sky-700 border border-sky-200',
  AWAITING_ENTRY:               'bg-slate-100 text-slate-700 border border-slate-200',
  ACTIVE:                       'bg-green-50 text-green-700 border border-green-200',
  SQUARING_OFF:                 'bg-yellow-50 text-yellow-700 border border-yellow-200',
  COMPLETED:                    'bg-slate-100 text-slate-600 border border-slate-200',
  RECOVERY_PENDING:             'bg-orange-50 text-orange-700 border border-orange-200',
  DEGRADED:                     'bg-red-50 text-red-700 border border-red-200',
  MANUAL_INTERVENTION_REQUIRED: 'bg-red-50 text-red-700 border border-red-300 animate-pulse',
}

const RUN_STATUS_LABELS: Record<RunStatus, string> = {
  SCHEDULED:                    'Scheduled',
  ENTRY_IN_PROGRESS:            'Entering',
  AWAITING_ENTRY:               'Awaiting Entry',
  ACTIVE:                       'Active',
  SQUARING_OFF:                 'Squaring Off',
  COMPLETED:                    'Completed',
  RECOVERY_PENDING:             'Recovery',
  DEGRADED:                     'Degraded',
  MANUAL_INTERVENTION_REQUIRED: 'Manual Required',
}

interface RunStatusBadgeProps {
  status: RunStatus
  className?: string
}

export function RunStatusBadge({ status, className }: RunStatusBadgeProps) {
  return (
    <span className={cn(
      'inline-flex items-center px-2 py-0.5 rounded-full text-xs font-medium',
      RUN_STATUS_STYLES[status],
      className,
    )}>
      {RUN_STATUS_LABELS[status]}
    </span>
  )
}

// ── Leg status badge ─────────────────────────────────────────────────────

const LEG_STATUS_STYLES: Record<LegStatus, string> = {
  PENDING:       'bg-slate-100 text-slate-600',
  ENTRY_ORDERED: 'bg-blue-50 text-blue-700',
  ACTIVE:        'bg-green-50 text-green-700',
  EXIT_ORDERED:  'bg-yellow-50 text-yellow-700',
  CLOSED:        'bg-slate-100 text-slate-600',
  FAILED:        'bg-red-50 text-red-700',
}

interface LegStatusBadgeProps {
  status: LegStatus
  className?: string
}

export function LegStatusBadge({ status, className }: LegStatusBadgeProps) {
  return (
    <span className={cn(
      'inline-flex items-center px-2 py-0.5 rounded-full text-xs font-medium',
      LEG_STATUS_STYLES[status],
      className,
    )}>
      {status.replace('_', ' ')}
    </span>
  )
}

// ── Generic badge ────────────────────────────────────────────────────────

interface BadgeProps {
  children: React.ReactNode
  variant?: 'default' | 'success' | 'warning' | 'danger' | 'info'
  className?: string
}

const BADGE_VARIANTS = {
  default: 'bg-slate-100 text-slate-700',
  success: 'bg-green-50 text-green-700',
  warning: 'bg-yellow-50 text-yellow-700',
  danger:  'bg-red-50 text-red-700',
  info:    'bg-blue-50 text-blue-700',
}

export function Badge({ children, variant = 'default', className }: BadgeProps) {
  return (
    <span className={cn(
      'inline-flex items-center px-2 py-0.5 rounded-full text-xs font-medium',
      BADGE_VARIANTS[variant],
      className,
    )}>
      {children}
    </span>
  )
}
