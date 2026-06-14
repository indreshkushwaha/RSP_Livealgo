import { AlertCircle } from 'lucide-react'
import { Card } from '@/components/common/Card'
import type { Run } from '@/types'

interface EntryFailureBannerProps {
  run: Run
}

/**
 * Read-only notice when a run completed without placing entry orders.
 */
export default function EntryFailureBanner({ run }: EntryFailureBannerProps) {
  return (
    <Card className="border-amber-200 bg-amber-50">
      <div className="p-4">
        <div className="flex items-start gap-3">
          <AlertCircle className="w-5 h-5 text-amber-600 shrink-0 mt-0.5" />
          <div className="flex-1 min-w-0">
            <h2 className="text-sm font-semibold text-amber-900">Entry did not proceed</h2>
            {run.failureReason && (
              <p className="text-sm text-amber-800 mt-1">{run.failureReason}</p>
            )}
            <p className="text-xs text-amber-700 mt-2">
              No orders were placed. Create a new run to try again with adjusted settings.
            </p>
          </div>
        </div>
      </div>
    </Card>
  )
}
