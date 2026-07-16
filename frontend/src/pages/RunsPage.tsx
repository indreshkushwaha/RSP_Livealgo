import { useState } from 'react'
import { Activity, RefreshCw } from 'lucide-react'
import { useNavigate } from 'react-router-dom'
import { CreateRunModal } from '@/components/run/CreateRunModal'
import { Card } from '@/components/common/Card'
import { RunStatusBadge } from '@/components/common/Badge'
import { PnlDisplay } from '@/components/common/PnlDisplay'
import { Spinner } from '@/components/common/Spinner'
import { EmptyState } from '@/components/common/EmptyState'
import { useRuns } from '@/hooks/useRuns'
import { formatDateTime, formatPercent } from '@/utils/format'
import { cn } from '@/utils/cn'
import type { Run } from '@/types'

/**
 * runPnlPercent — % P&L relative to the margin blocked for a run.
 * Returns null when the run has no stored margin (legacy runs) so callers
 * can render a neutral placeholder instead of a misleading percentage.
 */
function runPnlPercent(run: Run): number | null {
  const margin = run.margin !== null ? parseFloat(run.margin) : NaN
  if (isNaN(margin) || margin <= 0) return null
  const totalPnl = parseFloat(run.realisedPnl) + parseFloat(run.unrealisedPnl)
  return (totalPnl / margin) * 100
}

function PnlPercentDisplay({ run }: { run: Run }) {
  const pct = runPnlPercent(run)
  const colourClass =
    pct === null ? 'text-slate-600'
    : pct > 0 ? 'text-green-600'
    : pct < 0 ? 'text-red-600'
    : 'text-slate-600'
  return <span className={cn('text-sm font-mono', colourClass)}>{formatPercent(pct)}</span>
}

/**
 * Runs page — full list of all runs with status and P&L.
 *
 * Layout:
 *   Mobile:  card list (tap to open detail)
 *   Tablet:  same, wider cards
 *   Desktop: table view within a card
 */
export default function RunsPage() {
  const { data, isLoading, isError, refetch, isFetching } = useRuns({ size: 50 })
  const navigate = useNavigate()
  const [createModalOpen, setCreateModalOpen] = useState(false)

  return (
    <div className="space-y-4">

      {/* ── Header ───────────────────────────────────────────────── */}
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-lg sm:text-xl font-semibold text-slate-900">Runs</h1>
          <p className="text-xs sm:text-sm text-slate-600 mt-0.5">
          {data ? `${data.totalElements} total runs` : 'Loading...'}
          </p>
        </div>
        <div className="flex items-center gap-2">
          <button
            onClick={() => refetch()}
            disabled={isFetching}
            className="p-2 rounded-lg text-slate-600 hover:text-slate-900 hover:bg-slate-100 transition-colors disabled:opacity-50"
            aria-label="Refresh"
          >
            <RefreshCw className={`w-4 h-4 ${isFetching ? 'animate-spin' : ''}`} />
          </button>
          <button
            onClick={() => setCreateModalOpen(true)}
            className="px-3 py-2 rounded-lg bg-brand-600 hover:bg-brand-500 text-white text-sm font-medium transition-colors"
          >
            + New Run
          </button>
        </div>
      </div>

      {/* ── Content ──────────────────────────────────────────────── */}
      <Card>
        {isLoading ? (
          <Spinner centered />
        ) : isError ? (
          <EmptyState
            title="Failed to load runs"
            description="Ensure the backend is running and try refreshing."
            action={
              <button
                onClick={() => refetch()}
                className="text-xs text-brand-600 hover:text-brand-500"
              >
                Retry
              </button>
            }
          />
        ) : !data?.content?.length ? (
          <EmptyState
            icon={<Activity className="w-5 h-5" />}
            title="No runs found"
            description="Create your first run using the New Run button above."
            action={
              <button
                onClick={() => setCreateModalOpen(true)}
                className="text-xs text-brand-600 hover:text-brand-500"
              >
                + New Run
              </button>
            }
          />
        ) : (
          <>
            {/* Mobile/tablet: card list */}
            <div className="divide-y divide-slate-200 md:hidden">
              {(data?.content ?? []).map((run: Run) => (
                <button
                  key={run.id}
                  onClick={() => navigate(`/runs/${run.id}`)}
                  className="w-full px-4 py-3 text-left hover:bg-slate-100/50 transition-colors"
                >
                  <div className="flex items-start justify-between">
                    <div>
                      <p className="text-sm font-medium text-slate-900">
                        {run.targetInstrument} · {run.strategyName}
                      </p>
                      <p className="text-xs text-slate-500 mt-0.5">
                        Expiry {run.expiryDate} · Created {formatDateTime(run.createdAt)}
                      </p>
                    </div>
                    <RunStatusBadge status={run.status} className="ml-2 flex-shrink-0" />
                  </div>
                  {run.failureReason && (
                    <p className="text-xs text-red-600 mt-1 line-clamp-1">{run.failureReason}</p>
                  )}
                  <div className="flex items-center gap-4 mt-2">
                    <div>
                      <p className="text-xs text-slate-500">Realised</p>
                      <PnlDisplay value={run.realisedPnl} size="sm" />
                    </div>
                    <div>
                      <p className="text-xs text-slate-500">MTM</p>
                      <PnlDisplay value={run.unrealisedPnl} size="sm" />
                    </div>
                    <div>
                      <p className="text-xs text-slate-500">% P&amp;L</p>
                      <PnlPercentDisplay run={run} />
                    </div>
                  </div>
                </button>
              ))}
            </div>

            {/* Desktop: table */}
            <div className="hidden md:block overflow-x-auto">
              <table className="w-full text-sm">
                <thead>
                  <tr className="border-b border-slate-200">
                    {['Instrument', 'Strategy', 'Expiry', 'Status', 'Realised P&L', 'MTM', '% P&L', 'Created'].map((h) => (
                      <th key={h} className="px-4 py-3 text-left text-xs font-medium text-slate-500 uppercase tracking-wide">
                        {h}
                      </th>
                    ))}
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-200">
                  {(data?.content ?? []).map((run: Run) => (
                    <tr
                      key={run.id}
                      onClick={() => navigate(`/runs/${run.id}`)}
                      className="hover:bg-slate-100/50 cursor-pointer transition-colors"
                    >
                      <td className="px-4 py-3 font-medium text-slate-900">{run.targetInstrument}</td>
                      <td className="px-4 py-3 text-slate-600">{run.strategyName}</td>
                      <td className="px-4 py-3 text-slate-600 font-mono">{run.expiryDate}</td>
                      <td className="px-4 py-3">
                        <RunStatusBadge status={run.status} />
                        {run.failureReason && (
                          <p className="text-xs text-red-600 mt-1 line-clamp-1 max-w-xs">{run.failureReason}</p>
                        )}
                      </td>
                      <td className="px-4 py-3"><PnlDisplay value={run.realisedPnl} size="sm" /></td>
                      <td className="px-4 py-3"><PnlDisplay value={run.unrealisedPnl} size="sm" /></td>
                      <td className="px-4 py-3"><PnlPercentDisplay run={run} /></td>
                      <td className="px-4 py-3 text-slate-500 text-xs">{formatDateTime(run.createdAt)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </>
        )}
      </Card>

      <CreateRunModal
        open={createModalOpen}
        onClose={() => setCreateModalOpen(false)}
        onCreated={(runId) => navigate(`/runs/${runId}`)}
      />
    </div>
  )
}
