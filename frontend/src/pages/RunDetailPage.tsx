import { useState } from 'react'
import { useParams, useNavigate } from 'react-router-dom'
import { ArrowLeft, Activity } from 'lucide-react'
import { Card } from '@/components/common/Card'
import { RunStatusBadge, LegStatusBadge, Badge } from '@/components/common/Badge'
import { PnlDisplay } from '@/components/common/PnlDisplay'
import { Spinner } from '@/components/common/Spinner'
import { EmptyState } from '@/components/common/EmptyState'
import { useRun, useRunLegs, useRunPairs, useForceCompleteRun } from '@/hooks/useRuns'
import { useAuthStore } from '@/store/authStore'
import { useUiStore } from '@/store/uiStore'
import { useRunSnapshot } from '@/store/wsStore'
import EntryFailureBanner from '@/components/run/EntryFailureBanner'
import RecoveryBanner from '@/components/run/RecoveryBanner'
import RunActivityFeed from '@/components/run/RunActivityFeed'
import { isRunFailureState, isRunOperational, isRunTerminal } from '@/types/enums'
import type { ApiError, OptionPair, PhaseSpreadConfig } from '@/types'
import { formatDateTime, formatPrice } from '@/utils/format'

/**
 * Derive what an ACTIVE pair is waiting for next, matching PhaseSpreadStrategy.evaluate:
 *   - At the final phase (phase >= maxAdjustments - 1): the pair final-closes when its
 *     short premium >= finalTrigger.
 *   - Otherwise: when the short premium >= triggers[phase], the OPPOSITE pair rolls.
 */
function nextTriggerFor(pair: OptionPair, config: PhaseSpreadConfig) {
  const finalIdx = config.maxAdjustments - 1
  const isFinal = pair.phase >= finalIdx
  const threshold = isFinal ? config.finalTrigger : config.triggers[pair.phase]
  const action = isFinal ? `Final-close ${pair.pairType}` : `Roll ${pair.pairType === 'CE' ? 'PE' : 'CE'}`
  return { threshold, action, isFinal }
}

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
  const { data: pairs = [] } = useRunPairs(id!)
  const snapshot = useRunSnapshot(id!)
  const forceCompleteMutation = useForceCompleteRun()
  const user = useAuthStore((s) => s.user)
  const openConfirmDialog = useUiStore((s) => s.openConfirmDialog)
  const [actionError, setActionError] = useState<string | null>(null)

  const handleForceComplete = () => {
    if (!run || !user) return

    const hasOpenPositions = isRunOperational(run.status) && legs.length > 0
    const message = hasOpenPositions
      ? 'This will stop monitoring this run and mark it completed.\n\nOpen broker positions will NOT be closed automatically — close them manually in Kite if needed.'
      : 'This will stop monitoring this run and mark it completed. This action cannot be undone.'

    openConfirmDialog({
      title: 'Mark run as completed?',
      message,
      confirmLabel: 'Mark Completed',
      variant: 'danger',
      onConfirm: async () => {
        setActionError(null)
        try {
          await forceCompleteMutation.mutateAsync({
            runId: run.id,
            initiatedBy: user.email,
            reason: 'Manual force-complete from UI',
          })
        } catch (err) {
          const apiError = err as ApiError
          setActionError(apiError.detail ?? 'Failed to mark run as completed')
        }
      },
    })
  }

  if (isLoading) return <Spinner centered />

  if (isError || !run) {
    return (
      <EmptyState
        title="Run not found"
        description="This run may have been deleted or the ID is incorrect."
        action={
          <button
            onClick={() => navigate('/runs')}
            className="text-sm text-brand-600 hover:text-brand-500"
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
          className="p-2 rounded-lg text-slate-600 hover:text-slate-900 hover:bg-slate-100 transition-colors"
          aria-label="Back to runs"
        >
          <ArrowLeft className="w-4 h-4" />
        </button>
        <div className="flex-1 min-w-0">
          <div className="flex items-center gap-2 flex-wrap">
            <h1 className="text-lg font-semibold text-slate-900">
              {run.targetInstrument}
            </h1>
            <RunStatusBadge status={run.status} />
          </div>
          <p className="text-xs text-slate-500 mt-0.5">
            {run.strategyName} · Expiry {run.expiryDate}
          </p>
          {actionError && (
            <p className="text-xs text-red-600 mt-1">{actionError}</p>
          )}
        </div>
        {!isRunTerminal(run.status) && (
          <button
            type="button"
            onClick={handleForceComplete}
            disabled={forceCompleteMutation.isPending || !user}
            className="shrink-0 px-3 py-2 rounded-lg border border-slate-300 text-slate-700 hover:bg-slate-100 text-sm transition-colors disabled:opacity-40 disabled:cursor-not-allowed"
          >
            {forceCompleteMutation.isPending ? 'Completing…' : 'Mark Completed'}
          </button>
        )}
      </div>

      {run.status === 'COMPLETED' && run.failureReason && (
        <EntryFailureBanner run={run} />
      )}

      {isRunFailureState(run.status) && (
        <RecoveryBanner run={run} />
      )}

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

      {/* ── Notifications (entry & roll activity) ─────────────────── */}
      <RunActivityFeed legs={legs} />

      {/* ── Phase & Adjustments (phase spread) ───────────────────── */}
      {run.configSnapshot && pairs.length > 0 && (
        <Card>
          <Card.Header
            title="Phase & Adjustments"
            subtitle="Where each pair is in its roll lifecycle and the premium it is watching"
          />
          <Card.Body>
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              {pairs.map((pair) => {
                const config = run.configSnapshot!
                const { threshold, action, isFinal } = nextTriggerFor(pair, config)
                const shortLeg = legs.find((l) => l.id === pair.shortLegId)
                const shortLtp = shortLeg
                  ? snapshot?.legs.find((l) => l.legId === shortLeg.id)?.ltp ?? null
                  : null
                const isActive = pair.status === 'ACTIVE'
                return (
                  <div key={pair.id} className="rounded-lg border border-slate-200 p-3">
                    <div className="flex items-center justify-between">
                      <span className="text-sm font-semibold text-slate-900">{pair.pairType} pair</span>
                      <Badge variant={isActive ? 'success' : 'default'}>
                        {pair.status.replace('_', ' ')}
                      </Badge>
                    </div>
                    <div className="grid grid-cols-3 gap-2 mt-2 text-xs">
                      <div>
                        <p className="text-slate-500">Phase</p>
                        <p className="text-slate-800 font-mono mt-0.5">
                          {pair.phase} / {config.maxAdjustments}
                        </p>
                      </div>
                      <div>
                        <p className="text-slate-500">Premium (short)</p>
                        <p className="text-slate-800 font-mono mt-0.5">
                          {isActive ? formatPrice(shortLtp) : '—'}
                        </p>
                      </div>
                      <div>
                        <p className="text-slate-500">Next trigger</p>
                        <p className="text-slate-800 font-mono mt-0.5">
                          {isActive ? `₹${threshold}` : '—'}
                        </p>
                      </div>
                    </div>
                    {isActive && (
                      <p className="text-[11px] text-slate-500 mt-2">
                        {action} when short premium ≥ ₹{threshold}
                        {isFinal ? ' (final phase)' : ''}
                      </p>
                    )}
                  </div>
                )
              })}
            </div>
          </Card.Body>
        </Card>
      )}

      {/* ── Strategy configuration (frozen snapshot) ─────────────── */}
      {run.configSnapshot && (
        <Card>
          <Card.Header
            title="Strategy Configuration"
            subtitle="Frozen when the run was created"
          />
          <Card.Body>
            <dl className="grid grid-cols-2 sm:grid-cols-3 gap-x-4 gap-y-3 text-sm">
              {[
                { label: 'Entry', value: `${run.configSnapshot.entryDay} ${run.configSnapshot.entryTime}` },
                { label: 'Exit', value: `${run.configSnapshot.exitDay} ${run.configSnapshot.exitTime}` },
                { label: 'Target Premium', value: `₹${run.configSnapshot.targetPremium} ± ${run.configSnapshot.premiumTolerance}` },
                { label: 'Hedge Distance', value: String(run.configSnapshot.hedgeDistance) },
                { label: 'Max Adjustments', value: String(run.configSnapshot.maxAdjustments) },
                { label: 'Stoploss', value: `₹${run.configSnapshot.stoplossAmount}` },
                {
                  label: 'Target Profit',
                  value: run.configSnapshot.targetProfitAmount != null
                    ? `₹${run.configSnapshot.targetProfitAmount}`
                    : 'Disabled',
                },
                { label: 'Triggers', value: run.configSnapshot.triggers.join(' · ') },
                { label: 'Final Trigger', value: `₹${run.configSnapshot.finalTrigger}` },
              ].map(({ label, value }) => (
                <div key={label}>
                  <dt className="text-xs text-slate-500">{label}</dt>
                  <dd className="text-slate-800 font-mono mt-0.5 text-xs sm:text-sm">{value}</dd>
                </div>
              ))}
            </dl>
          </Card.Body>
        </Card>
      )}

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
            <div className="divide-y divide-slate-200 md:hidden">
              {legs.map((leg) => {
                const snapshotLeg = snapshot?.legs.find((l) => l.legId === leg.id)
                const ltp = snapshotLeg?.ltp
                return (
                  <div key={leg.id} className="px-4 py-3">
                    <div className="flex items-center justify-between">
                      <div className="flex items-center gap-2">
                        <span className="text-sm font-mono text-slate-900">{leg.tradingSymbol}</span>
                        <span className="text-xs text-slate-500">{leg.optionType} · {leg.side}</span>
                        {leg.pairRole && <Badge variant={leg.pairRole === 'SHORT' ? 'warning' : 'info'}>{leg.pairRole}</Badge>}
                      </div>
                      <LegStatusBadge status={leg.status} />
                    </div>
                    <div className="grid grid-cols-4 gap-2 mt-2 text-xs">
                      <div>
                        <p className="text-slate-500">Strike</p>
                        <p className="text-slate-800 font-mono">{formatPrice(leg.strikePrice)}</p>
                      </div>
                      <div>
                        <p className="text-slate-500">Entry</p>
                        <p className="text-slate-800 font-mono">{formatPrice(leg.entryPrice)}</p>
                      </div>
                      <div>
                        <p className="text-slate-500">LTP</p>
                        <p className="text-slate-800 font-mono">{formatPrice(ltp)}</p>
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
                  <tr className="border-b border-slate-200">
                    {['Symbol', 'Type', 'Role', 'Strike', 'Side', 'Qty', 'Entry', 'LTP', 'P&L', 'Status'].map((h) => (
                      <th key={h} className="px-4 py-3 text-left text-xs font-medium text-slate-500 uppercase tracking-wide">
                        {h}
                      </th>
                    ))}
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-200">
                  {legs.map((leg) => {
                    const snapshotLeg = snapshot?.legs.find((l) => l.legId === leg.id)
                    return (
                      <tr key={leg.id}>
                        <td className="px-4 py-3 font-mono text-slate-900">{leg.tradingSymbol}</td>
                        <td className="px-4 py-3 text-slate-600">{leg.optionType}</td>
                        <td className="px-4 py-3">
                          {leg.pairRole
                            ? <Badge variant={leg.pairRole === 'SHORT' ? 'warning' : 'info'}>{leg.pairRole}</Badge>
                            : <span className="text-slate-400">—</span>}
                        </td>
                        <td className="px-4 py-3 font-mono text-slate-600">{formatPrice(leg.strikePrice)}</td>
                        <td className="px-4 py-3 text-slate-600">{leg.side}</td>
                        <td className="px-4 py-3 font-mono text-slate-600">{Math.abs(leg.quantity)}</td>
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
                <dd className="text-slate-800 font-mono mt-0.5 text-xs sm:text-sm">{value}</dd>
              </div>
            ))}
          </dl>
        </Card.Body>
      </Card>

    </div>
  )
}
