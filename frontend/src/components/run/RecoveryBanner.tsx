import { AlertTriangle } from 'lucide-react'
import { Card } from '@/components/common/Card'
import { useReconciliationStatus, useRecoverRun } from '@/hooks/useRuns'
import { useAuthStore } from '@/store/authStore'
import { useUiStore } from '@/store/uiStore'
import type { Run } from '@/types'
import type { ApiError } from '@/types'
import { useState } from 'react'

interface RecoveryBannerProps {
  run: Run
}

/**
 * Shown when a run is in a failure state — offers sync, square-off, or mark completed.
 */
export default function RecoveryBanner({ run }: RecoveryBannerProps) {
  const user = useAuthStore((s) => s.user)
  const openConfirmDialog = useUiStore((s) => s.openConfirmDialog)
  const { data: reconciliation } = useReconciliationStatus(run.id, true)
  const recoverMutation = useRecoverRun()
  const [actionError, setActionError] = useState<string | null>(null)

  const mismatchCount = reconciliation?.mismatches.length ?? 0
  const summary = mismatchCount > 0
    ? `${mismatchCount} issue${mismatchCount !== 1 ? 's' : ''} detected — manual orders on Kite are ignored.`
    : 'Broker drift was detected. Choose how to proceed.'

  const runRecovery = (action: 'SYNC_MISSING' | 'SQUARE_OFF' | 'FORCE_COMPLETE', config: {
    title: string
    message: string
    confirmLabel: string
    variant: 'danger' | 'warning' | 'default'
  }) => {
    if (!user) return
    openConfirmDialog({
      ...config,
      onConfirm: async () => {
        setActionError(null)
        try {
          await recoverMutation.mutateAsync({
            runId: run.id,
            action,
            initiatedBy: user.email,
            reason: `Manual ${action} from recovery UI`,
          })
        } catch (err) {
          const apiError = err as ApiError
          setActionError(apiError.detail ?? 'Recovery action failed')
        }
      },
    })
  }

  return (
    <Card className="border-orange-200 bg-orange-50">
      <div className="p-4 space-y-3">
        <div className="flex items-start gap-3">
          <AlertTriangle className="w-5 h-5 text-orange-600 shrink-0 mt-0.5" />
          <div className="flex-1 min-w-0">
            <h2 className="text-sm font-semibold text-orange-900">Recovery required</h2>
            <p className="text-sm text-orange-800 mt-1">{summary}</p>
            {run.failureReason && (
              <p className="text-xs text-orange-700 mt-1 font-mono">{run.failureReason}</p>
            )}
            {actionError && (
              <p className="text-xs text-red-600 mt-2">{actionError}</p>
            )}
          </div>
        </div>

        <div className="flex flex-wrap gap-2">
          <button
            type="button"
            disabled={recoverMutation.isPending || !user}
            onClick={() => runRecovery('SYNC_MISSING', {
              title: 'Sync missing orders?',
              message: 'Heal order rows from Kite using algo client tags and advance legs if fills are found.\n\nManual Kite orders are not imported.',
              confirmLabel: 'Sync missing',
              variant: 'default',
            })}
            className="px-3 py-2 rounded-lg bg-brand-600 hover:bg-brand-500 text-white text-sm disabled:opacity-40"
          >
            {recoverMutation.isPending ? 'Working…' : 'Sync missing'}
          </button>
          <button
            type="button"
            disabled={recoverMutation.isPending || !user}
            onClick={() => runRecovery('SQUARE_OFF', {
              title: 'Square off remaining positions?',
              message: 'Place exit orders for all open legs and close the run.\n\nThis uses the same flow as a manual square-off.',
              confirmLabel: 'Square off',
              variant: 'warning',
            })}
            className="px-3 py-2 rounded-lg border border-amber-400 bg-amber-100 hover:bg-amber-200 text-amber-900 text-sm disabled:opacity-40"
          >
            Square off
          </button>
          <button
            type="button"
            disabled={recoverMutation.isPending || !user}
            onClick={() => runRecovery('FORCE_COMPLETE', {
              title: 'Mark run as completed?',
              message: 'Stop monitoring this run without placing exit orders.\n\nClose any open broker positions manually in Kite if needed.',
              confirmLabel: 'Mark completed',
              variant: 'danger',
            })}
            className="px-3 py-2 rounded-lg border border-slate-300 text-slate-700 hover:bg-slate-100 text-sm disabled:opacity-40"
          >
            Mark completed
          </button>
        </div>
      </div>
    </Card>
  )
}
