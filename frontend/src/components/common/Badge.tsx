import { cn } from '@/utils/cn'
import type { RunStatus, LegStatus, BrokerOrderStatus } from '@/types'

/**
 * Badge — status indicator pill.
 * Used in run tables, leg lists, and order history.
 *
 * Design: Tailwind utility classes map directly to status semantics.
 * Mobile: same size as desktop (small pill is readable on all screens).
 */

// ── Run status badge ─────────────────────────────────────────────────────

const RUN_STATUS_STYLES: Record<RunStatus, string> = {
  SCHEDULED:                    'bg-indigo-950 text-indigo-300 border border-indigo-800',
  ENTRY_IN_PROGRESS:            'bg-sky-950 text-sky-300 border border-sky-800',
  AWAITING_ENTRY:               'bg-slate-800 text-slate-300 border border-slate-700',
  ACTIVE:                       'bg-green-950 text-green-300 border border-green-800',
  SQUARING_OFF:                 'bg-yellow-950 text-yellow-300 border border-yellow-800',
  COMPLETED:                    'bg-slate-900 text-slate-500 border border-slate-700',
  RECOVERY_PENDING:             'bg-orange-950 text-orange-300 border border-orange-800',
  DEGRADED:                     'bg-red-950 text-red-300 border border-red-800',
  MANUAL_INTERVENTION_REQUIRED: 'bg-red-900 text-red-200 border border-red-700 animate-pulse',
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
  PENDING:       'bg-slate-800 text-slate-400',
  ENTRY_ORDERED: 'bg-blue-950 text-blue-300',
  ACTIVE:        'bg-green-950 text-green-300',
  EXIT_ORDERED:  'bg-yellow-950 text-yellow-300',
  CLOSED:        'bg-slate-900 text-slate-500',
  FAILED:        'bg-red-950 text-red-300',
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
  default: 'bg-slate-800 text-slate-300',
  success: 'bg-green-950 text-green-300',
  warning: 'bg-yellow-950 text-yellow-300',
  danger:  'bg-red-950 text-red-300',
  info:    'bg-blue-950 text-blue-300',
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
