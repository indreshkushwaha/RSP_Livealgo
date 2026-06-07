/**
 * Dashboard page — placeholder for Phase 1.
 *
 * Will contain:
 * - Live P&L summary cards
 * - Active runs table
 * - WebSocket-driven position snapshots
 * - Market status indicator
 */
export default function DashboardPage() {
  return (
    <div className="space-y-4">
      {/* Page header */}
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-lg sm:text-xl font-semibold text-slate-100">Dashboard</h1>
          <p className="text-xs sm:text-sm text-slate-400 mt-0.5">Live trading overview</p>
        </div>
        <span className="badge bg-slate-800 text-slate-400">Phase 1 — Bootstrap</span>
      </div>

      {/* Placeholder cards — responsive grid */}
      <div className="grid grid-cols-2 md:grid-cols-4 gap-3">
        {['Total P&L', 'Active Runs', 'Open Positions', 'MTM'].map((label) => (
          <div key={label} className="card p-4">
            <p className="text-xs text-slate-500 uppercase tracking-wide">{label}</p>
            <p className="text-xl font-mono font-semibold text-slate-300 mt-1">—</p>
          </div>
        ))}
      </div>

      {/* Placeholder table */}
      <div className="card p-4">
        <p className="text-sm text-slate-500 text-center py-8">
          No active runs. Backend not yet connected.
        </p>
      </div>
    </div>
  )
}
