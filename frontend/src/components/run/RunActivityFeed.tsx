import { Bell } from 'lucide-react'
import { Card } from '@/components/common/Card'
import { Badge } from '@/components/common/Badge'
import { EmptyState } from '@/components/common/EmptyState'
import { formatDateTime } from '@/utils/format'
import type { Leg } from '@/types'
import { buildRunActivity } from './runActivity'

/**
 * Notifications / activity feed for a single run — entry selections and roll
 * (covered → opened) updates, derived from the run's legs. Newest first.
 */
export default function RunActivityFeed({ legs }: { legs: Leg[] }) {
  const events = buildRunActivity(legs)

  return (
    <Card>
      <Card.Header title="Notifications" subtitle="Entry & roll updates for this run" />
      {events.length === 0 ? (
        <EmptyState
          icon={<Bell className="w-4 h-4" />}
          title="No activity yet"
          description="Entry and roll updates will appear here."
        />
      ) : (
        <ul className="divide-y divide-slate-200">
          {events.map((e) => (
            <li key={e.id} className="px-4 py-3 flex items-start gap-3">
              <Badge variant={e.type === 'ROLL' ? 'warning' : 'info'} className="mt-0.5 shrink-0">
                {e.type === 'ROLL' ? 'Roll' : 'Entry'}
              </Badge>
              <div className="flex-1 min-w-0">
                <div className="flex items-center justify-between gap-2">
                  <span className="text-sm font-medium text-slate-900">{e.title}</span>
                  <span className="text-[11px] text-slate-500 font-mono shrink-0">{formatDateTime(e.at)}</span>
                </div>
                <div className="mt-1 space-y-0.5">
                  {e.lines.map((line, i) => (
                    <p key={i} className="text-xs text-slate-600 font-mono">{line}</p>
                  ))}
                </div>
              </div>
            </li>
          ))}
        </ul>
      )}
    </Card>
  )
}
