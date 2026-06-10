import { Activity } from 'lucide-react'
import { Card } from '@/components/common/Card'
import { PnlDisplay } from '@/components/common/PnlDisplay'
import { Spinner } from '@/components/common/Spinner'
import { EmptyState } from '@/components/common/EmptyState'
import { RunStatusBadge } from '@/components/common/Badge'
import IndexTickerBar from '@/components/dashboard/IndexTickerBar'
import { useDashboardSnapshot, useWsStatus, useWsStore } from '@/store/wsStore'
import { useRuns } from '@/hooks/useRuns'
import { formatDateTime } from '@/utils/format'
import { useNavigate } from 'react-router-dom'
import type { Run } from '@/types'

/**
 * Dashboard page — live trading overview.
 *
 * Layout:
 *   Mobile:  stacked single-column cards
 *   Tablet:  2-column summary + full-width run list
 *   Desktop: 4-column summary + full-width run list
 *
 * Data sources:
 *   - Summary cards: DashboardSnapshot from WebSocket (wsStore)
 *   - Run list: React Query for run metadata; per-run P&L from WebSocket runSnapshots (live)
 */
export default function DashboardPage() {
  const snapshot = useDashboardSnapshot()
  const wsStatus = useWsStatus()
  const runSnapshots = useWsStore((s) => s.runSnapshots)
  const { data: runsPage, isLoading, isError } = useRuns({ size: 20 })
  const navigate = useNavigate()

  return (
    <div className="space-y-4">

      {/* ── Page header ──────────────────────────────────────────── */}
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-lg sm:text-xl font-semibold text-slate-900">Dashboard</h1>
          <p className="text-xs sm:text-sm text-slate-600 mt-0.5">Live trading overview</p>
        </div>
        <WsStatusPill status={wsStatus} />
      </div>

      {/* ── Live index ticker ────────────────────────────────────── */}
      <IndexTickerBar />

      {/* ── Summary cards ────────────────────────────────────────── */}
      <div className="grid grid-cols-2 md:grid-cols-4 gap-3">
        <SummaryCard
          label="Total P&L"
          value={<PnlDisplay value={snapshot?.totalPnl ?? null} size="lg" />}
        />
        <SummaryCard
          label="Realised"
          value={<PnlDisplay value={snapshot?.totalRealisedPnl ?? null} />}
        />
        <SummaryCard
          label="Active Runs"
          value={
            <span className="text-xl font-mono font-bold text-slate-900">
              {snapshot?.activeRunCount ?? '—'}
            </span>
          }
        />
        <SummaryCard
          label="MTM"
          value={<PnlDisplay value={snapshot?.totalUnrealisedPnl ?? null} />}
        />
      </div>

      {/* ── Active runs list ─────────────────────────────────────── */}
      <Card>
        <Card.Header
          title="Active Runs"
          subtitle={
            snapshot
              ? `Last updated ${formatDateTime(snapshot.generatedAt)}`
              : 'Waiting for live data...'
          }
        />
        <Card.Body className="p-0">
          {isLoading ? (
            <Spinner centered />
          ) : isError ? (
            <EmptyState
              title="Failed to load runs"
              description="Check that the backend is running."
            />
          ) : !(runsPage?.content?.length) ? (
            <EmptyState
              icon={<Activity className="w-5 h-5" />}
              title="No runs yet"
              description="Start a run from the Runs page."
            />
          ) : (
            <div className="divide-y divide-slate-200">
              {runsPage.content.map((run: Run) => (
                <button
                  key={run.id}
                  onClick={() => navigate(`/runs/${run.id}`)}
                  className="w-full flex items-center justify-between px-4 py-3 hover:bg-slate-100/50 transition-colors text-left"
                >
                  <div className="min-w-0">
                    <div className="flex items-center gap-2">
                      <span className="text-sm font-medium text-slate-900 truncate">
                        {run.targetInstrument}
                      </span>
                      <RunStatusBadge status={run.status} />
                    </div>
                    <p className="text-xs text-slate-500 mt-0.5">
                      {run.strategyName} · Exp {run.expiryDate}
                    </p>
                  </div>
                  <PnlDisplay
                    value={
                      runSnapshots.get(run.id)?.totalPnl
                        ?? (parseFloat(run.realisedPnl) + parseFloat(run.unrealisedPnl))
                    }
                    size="sm"
                  />
                </button>
              ))}
            </div>
          )}
        </Card.Body>
      </Card>

    </div>
  )
}

// ── Sub-components ──────────────────────────────────────────────────────

function SummaryCard({ label, value }: { label: string; value: React.ReactNode }) {
  return (
    <Card className="p-4">
      <p className="text-xs text-slate-500 uppercase tracking-wide">{label}</p>
      <div className="mt-1">{value}</div>
    </Card>
  )
}

function WsStatusPill({ status }: { status: string }) {
  const dotClass =
    status === 'connected'    ? 'bg-green-500' :
    status === 'connecting'   ? 'bg-yellow-400 animate-pulse' :
    status === 'error'        ? 'bg-red-400' :
    'bg-slate-500'

  const label =
    status === 'connected'  ? 'Live' :
    status === 'connecting' ? 'Connecting' :
    status === 'error'      ? 'Error' :
    'Offline'

  return (
    <div className="flex items-center gap-1.5">
      <span className={`w-2 h-2 rounded-full ${dotClass}`} />
      <span className="text-xs text-slate-600 hidden sm:inline">{label}</span>
    </div>
  )
}
