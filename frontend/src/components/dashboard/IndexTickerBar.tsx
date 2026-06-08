import { useIndexQuotes } from '@/store/wsStore'

function formatPrice(value: number | null | undefined): string {
  if (value == null || Number.isNaN(value)) return '—'
  return value.toLocaleString('en-IN', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  })
}

function isRecent(receivedAt: string | null | undefined): boolean {
  if (!receivedAt) return false
  const ageMs = Date.now() - new Date(receivedAt).getTime()
  return ageMs >= 0 && ageMs < 5000
}

/**
 * Live benchmark index strip — NIFTY, SENSEX, INDIA VIX, etc.
 */
export default function IndexTickerBar() {
  const indices = useIndexQuotes()

  if (!indices.length) {
    return null
  }

  return (
    <div className="overflow-x-auto -mx-3 sm:mx-0">
      <div className="flex gap-3 px-3 sm:px-0 sm:grid sm:grid-cols-3 min-w-max sm:min-w-0">
        {indices.map((index) => (
          <div
            key={index.tradingSymbol}
            className="flex-shrink-0 w-44 sm:w-auto rounded-xl border border-slate-800 bg-surface-900/80 px-4 py-3"
          >
            <div className="flex items-center justify-between gap-2">
              <p className="text-xs font-medium text-slate-400 uppercase tracking-wide truncate">
                {index.label}
              </p>
              {isRecent(index.receivedAt) && (
                <span className="flex items-center gap-1 flex-shrink-0">
                  <span className="w-1.5 h-1.5 rounded-full bg-green-400 animate-pulse" />
                  <span className="text-[10px] text-green-400/80">Live</span>
                </span>
              )}
            </div>
            <p className="mt-1 text-lg font-mono font-semibold text-slate-100 tabular-nums">
              {formatPrice(index.ltp)}
            </p>
          </div>
        ))}
      </div>
    </div>
  )
}
