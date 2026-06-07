/**
 * Runs page — placeholder for Phase 1.
 *
 * Will contain:
 * - Run list with status badges
 * - Start new run button
 * - Square-off controls
 * - Run history
 */
export default function RunsPage() {
  return (
    <div className="space-y-4">
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-lg sm:text-xl font-semibold text-slate-100">Runs</h1>
          <p className="text-xs sm:text-sm text-slate-400 mt-0.5">Manage trading runs</p>
        </div>
        <button
          disabled
          className="px-3 py-2 rounded-lg bg-brand-600 text-white text-sm font-medium opacity-50 cursor-not-allowed touch-target"
        >
          + New Run
        </button>
      </div>

      <div className="card p-4">
        <p className="text-sm text-slate-500 text-center py-8">
          Run management coming in Phase 19 (REST APIs).
        </p>
      </div>
    </div>
  )
}
