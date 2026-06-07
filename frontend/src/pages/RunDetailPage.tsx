import { useParams, useNavigate } from 'react-router-dom'
import { ArrowLeft, Activity } from 'lucide-react'
import { Card } from '@/components/common/Card'
import { RunStatusBadge, LegStatusBadge } from '@/components/common/Badge'
import { PnlDisplay } from '@/components/common/PnlDisplay'
import { Spinner } from '@/components/common/Spinner'
import { EmptyState } from '@/components/common/EmptyState'
import { useRun, useRunLegs } from '@/hooks/useRuns'
import { useRunSnapshot } from '@/store/wsStore'
import { formatDateTime, formatPrice } from '@/utils/format'

/**
 * Run detail page — full view of one run's state.
 *
 * Sections:
 *   1. Header:  instrument, strategy, status badge, back button
 *   2. P&L summary: realised, unrealised, charges (live from WebSocket snapshot)
 *   3. Legs:    table/cards showing each leg's status, price, P&L
 *   4. (Phase 19+) State history, broker orders, audit events
 *
 * Layout:
 *   Mobile:  stacked sections
 *   Desktop: 2-column (summary left, legs right) in Phase 21
 */
export default function RunDetailPage() {
  const { id } = useParams<{ id: string }>()
  const navigate = useNavigate()

  const { data: run, isLoading, isError } = useRun(id!)
  const { data: legs = [] } = useRunLegs(id!)
  const snapshot = useRunSnapshot(id!)

  if (isLoading) return <Spinner centered />

  if (isError || !run) {
    return (
      <EmptyState
        title="Run not found"
        description="This run may have been deleted or the ID is incorrect."
        action={
          <button
            onClick={() => navigate('/runs')}
            className="text-sm text-brand-400 hover:text-brand-300"
          >
            Back to Runs
          </button>
        }
      />
    )
  }

  // Use WebSocket snapshot values if available (more up-to-date), otherwise REST values
  const realisedPnl = snapshot?.realisedPnl ?? parseFloat(run.realisedPnl)
  const unrealisedPnl = snapshot?.unrealisedPnl ?? parseFloat(run.unrealisedPnl)
  const totalPnl = snapshot?.totalPnl ?? (realisedPnl + unrealisedPnl)

  return (
    <div className="space-y-4">

      {/* ── Header ───────────────────────────────────────────────── */}
      <div className="flex items-center gap-3">
        <button
          onClick={() => navigate('/runs')}
          className="p-2 rounded-lg text-slate-400 hover:text-slate-100 hover:bg-slate-800 transition-colors"
          aria-label="Back to runs"
        >
          <ArrowLeft className="w-4 h-4" />
        </button>
        <div className="flex-1 min-w-0">
          <div className="flex items-center gap-2 flex-wrap">
            <h1 className="text-lg font-semibold text-slate-100">
              {run.targetInstrument}
            </h1>
            <RunStatusBadge status={run.status} />
          </div>
          <p className="text-xs text-slate-500 mt-0.5">
            {run.strategyName} · Expiry {run.expiryDate}
          </p>
        </div>
      </div>

      {/* ── P&L summary cards ────────────────────────────────────── */}
      <div className="grid grid-cols-3 gap-3">
        <Card className="p-3 sm:p-4">
          <p className="text-xs text-slate-500 uppercase tracking-wide">Total P&L</p>
          <PnlDisplay value={totalPnl} size="lg" className="mt-1" />
        </Card>
        <Card className="p-3 sm:p-4">
          <p className="text-xs text-slate-500 uppercase tracking-wide">Realised</p>
          <PnlDisplay value={realisedPnl} className="mt-1" />
        </Card>
        <Card className="p-3 sm:p-4">
          <p className="text-xs text-slate-500 uppercase tracking-wide">MTM</p>
          <PnlDisplay value={unrealisedPnl} className="mt-1" />
        </Card>
      </div>

      {/* ── Legs ────────────────────────────────────────────────── */}
      <Card>
        <Card.Header
          title="Legs"
          subtitle={`${legs.length} leg${legs.length !== 1 ? 's' : ''}`}
        />
        {!legs.length ? (
          <EmptyState
            icon={<Activity className="w-4 h-4" />}
            title="No legs yet"
            description="Legs are created when the run enters the market."
          />
        ) : (
          <>
            {/* Mobile: stacked cards */}
            <div className="divide-y divide-slate-800 md:hidden">
              {legs.map((leg) => {
                const snapshotLeg = snapshot?.legs.find((l) => l.legId === leg.id)
                const ltp = snapshotLeg?.ltp
                return (
                  <div key={leg.id} className="px-4 py-3">
                    <div className="flex items-center justify-between">
                      <div>
                        <span className="text-sm font-mono text-slate-100">{leg.tradingSymbol}</span>
                        <span className="ml-2 text-xs text-slate-500">{leg.optionType} · {leg.side}</span>
                      </div>
                      <LegStatusBadge status={leg.status} />
                    </div>
                    <div className="grid grid-cols-3 gap-2 mt-2 text-xs">
                      <div>
                        <p className="text-slate-500">Entry</p>
                        <p className="text-slate-200 font-mono">{formatPrice(leg.entryPrice)}</p>
                      </div>
                      <div>
                        <p className="text-slate-500">LTP</p>
                        <p className="text-slate-200 font-mono">{formatPrice(ltp)}</p>
                      </div>
                      <div>
                        <p className="text-slate-500">P&L</p>
                        <PnlDisplay value={snapshotLeg?.legPnl ?? leg.legPnl} size="sm" />
                      </div>
                    </div>
                  </div>
                )
              })}
            </div>

            {/* Desktop: table */}
            <div className="hidden md:block overflow-x-auto">
              <table className="w-full text-sm">
                <thead>
                  <tr className="border-b border-slate-800">
                    {['Symbol', 'Type', 'Side', 'Qty', 'Entry', 'LTP', 'P&L', 'Status'].map((h) => (
                      <th key={h} className="px-4 py-3 text-left text-xs font-medium text-slate-500 uppercase tracking-wide">
                        {h}
                      </th>
                    ))}
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-800">
                  {legs.map((leg) => {
                    const snapshotLeg = snapshot?.legs.find((l) => l.legId === leg.id)
                    return (
                      <tr key={leg.id}>
                        <td className="px-4 py-3 font-mono text-slate-100">{leg.tradingSymbol}</td>
                        <td className="px-4 py-3 text-slate-400">{leg.optionType}</td>
                        <td className="px-4 py-3 text-slate-400">{leg.side}</td>
                        <td className="px-4 py-3 font-mono text-slate-400">{Math.abs(leg.quantity)}</td>
                        <td className="px-4 py-3 font-mono">{formatPrice(leg.entryPrice)}</td>
                        <td className="px-4 py-3 font-mono">{formatPrice(snapshotLeg?.ltp)}</td>
                        <td className="px-4 py-3">
                          <PnlDisplay value={snapshotLeg?.legPnl ?? leg.legPnl} size="sm" />
                        </td>
                        <td className="px-4 py-3"><LegStatusBadge status={leg.status} /></td>
                      </tr>
                    )
                  })}
                </tbody>
              </table>
            </div>
          </>
        )}
      </Card>

      {/* ── Meta ────────────────────────────────────────────────── */}
      <Card>
        <Card.Header title="Run Info" />
        <Card.Body>
          <dl className="grid grid-cols-2 sm:grid-cols-3 gap-x-4 gap-y-3 text-sm">
            {[
              { label: 'Run ID',       value: run.id.slice(0, 8) + '…' },
              { label: 'Lots',         value: String(run.lotSize) },
              { label: 'Max Loss',     value: `₹${run.maxLossLimit}` },
              { label: 'Entry At',     value: formatDateTime(run.entryAt) },
              { label: 'Exit At',      value: formatDateTime(run.exitAt) },
              { label: 'Charges',      value: `₹${run.totalCharges}` },
            ].map(({ label, value }) => (
              <div key={label}>
                <dt className="text-xs text-slate-500">{label}</dt>
                <dd className="text-slate-200 font-mono mt-0.5 text-xs sm:text-sm">{value}</dd>
              </div>
            ))}
          </dl>
        </Card.Body>
      </Card>

    </div>
  )
}
