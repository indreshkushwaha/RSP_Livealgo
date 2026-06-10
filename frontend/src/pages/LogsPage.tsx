import { useState, useCallback } from 'react'
import { useNavigate } from 'react-router-dom'
import { ScrollText, RefreshCw, Search, X, ChevronLeft, ChevronRight } from 'lucide-react'
import { Card } from '@/components/common/Card'
import { Spinner } from '@/components/common/Spinner'
import { EmptyState } from '@/components/common/EmptyState'
import { useAuditLogs } from '@/hooks/useAuditLogs'
import { formatDateTime } from '@/utils/format'
import type { AuditEvent } from '@/types'

// ── Severity config ───────────────────────────────────────────────────────

const SEVERITIES = ['', 'DEBUG', 'INFO', 'WARN', 'ERROR', 'CRITICAL'] as const
type Severity = (typeof SEVERITIES)[number]

const SEVERITY_STYLES: Record<string, { badge: string; row: string; dot: string }> = {
  DEBUG:    { badge: 'bg-slate-100 text-slate-600',          row: '',                          dot: 'bg-slate-400'   },
  INFO:     { badge: 'bg-blue-50 text-blue-700',             row: '',                          dot: 'bg-blue-500'    },
  WARN:     { badge: 'bg-yellow-50 text-yellow-700',         row: 'bg-yellow-50/50',           dot: 'bg-yellow-500'  },
  ERROR:    { badge: 'bg-red-50 text-red-700',             row: 'bg-red-50/50',              dot: 'bg-red-500'     },
  CRITICAL: { badge: 'bg-red-600 text-white font-semibold', row: 'bg-red-50 border-l-2 border-red-500', dot: 'bg-red-600 animate-pulse' },
}

function SeverityBadge({ severity }: { severity: string }) {
  const s = SEVERITY_STYLES[severity] ?? SEVERITY_STYLES.DEBUG
  return (
    <span className={`inline-flex items-center px-1.5 py-0.5 rounded text-xs font-mono ${s.badge}`}>
      {severity}
    </span>
  )
}

// ── Page ─────────────────────────────────────────────────────────────────

const PAGE_SIZE = 50

export default function LogsPage() {
  const navigate = useNavigate()
  const [page, setPage]         = useState(0)
  const [severity, setSeverity] = useState<Severity>('')
  const [search, setSearch]     = useState('')
  const [searchInput, setSearchInput] = useState('')
  const [expanded, setExpanded] = useState<string | null>(null)

  const { data, isLoading, isError, isFetching, refetch } = useAuditLogs({
    page,
    size: PAGE_SIZE,
    severity: severity || undefined,
    search:   search   || undefined,
  })

  const totalPages = data?.totalPages ?? 1
  const total      = data?.totalElements ?? 0

  const handleSearch = useCallback(() => {
    setSearch(searchInput.trim())
    setPage(0)
  }, [searchInput])

  const handleClearSearch = () => {
    setSearchInput('')
    setSearch('')
    setPage(0)
  }

  const handleSeverityChange = (s: Severity) => {
    setSeverity(s)
    setPage(0)
  }

  const toggleExpand = (id: string) => setExpanded(expanded === id ? null : id)

  return (
    <div className="space-y-4">

      {/* ── Header ─────────────────────────────────────────────────── */}
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-lg sm:text-xl font-semibold text-slate-900">Logs</h1>
          <p className="text-xs sm:text-sm text-slate-600 mt-0.5">
            {isLoading ? 'Loading…' : `${total.toLocaleString()} audit event${total !== 1 ? 's' : ''}`}
          </p>
        </div>
        <button
          onClick={() => refetch()}
          disabled={isFetching}
          className="p-2 rounded-lg text-slate-600 hover:text-slate-900 hover:bg-slate-100 transition-colors disabled:opacity-50"
          aria-label="Refresh"
        >
          <RefreshCw className={`w-4 h-4 ${isFetching ? 'animate-spin' : ''}`} />
        </button>
      </div>

      {/* ── Filters ────────────────────────────────────────────────── */}
      <div className="flex flex-col sm:flex-row items-start sm:items-center gap-3">
        {/* Severity tabs */}
        <div className="flex items-center gap-1 flex-wrap">
          {SEVERITIES.map((s) => (
            <button
              key={s || 'all'}
              onClick={() => handleSeverityChange(s)}
              className={`px-2.5 py-1 rounded-lg text-xs font-medium transition-colors ${
                severity === s
                  ? 'bg-brand-600 text-white'
                  : 'bg-slate-100 text-slate-600 hover:text-slate-900 hover:bg-slate-200'
              }`}
            >
              {s || 'All'}
            </button>
          ))}
        </div>

        {/* Search box */}
        <div className="flex items-center gap-2 flex-1 min-w-0">
          <div className="relative flex-1 min-w-0">
            <Search className="absolute left-2.5 top-1/2 -translate-y-1/2 w-3.5 h-3.5 text-slate-500 pointer-events-none" />
            <input
              type="text"
              value={searchInput}
              onChange={(e) => setSearchInput(e.target.value)}
              onKeyDown={(e) => e.key === 'Enter' && handleSearch()}
              placeholder="Search message, event type, source…"
              className="w-full pl-8 pr-8 py-1.5 text-sm bg-slate-100 border border-slate-300 rounded-lg text-slate-900 placeholder-slate-500 focus:outline-none focus:border-brand-500 focus:ring-1 focus:ring-brand-500"
            />
            {searchInput && (
              <button
                onClick={handleClearSearch}
                className="absolute right-2.5 top-1/2 -translate-y-1/2 text-slate-500 hover:text-slate-700"
              >
                <X className="w-3.5 h-3.5" />
              </button>
            )}
          </div>
          <button
            onClick={handleSearch}
            className="px-3 py-1.5 rounded-lg bg-slate-200 hover:bg-slate-300 text-slate-800 text-xs font-medium transition-colors flex-shrink-0"
          >
            Search
          </button>
        </div>
      </div>

      {/* ── Log table ──────────────────────────────────────────────── */}
      <Card>
        {isLoading ? (
          <Spinner centered />
        ) : isError ? (
          <EmptyState
            title="Failed to load logs"
            description="Ensure the backend is running and try refreshing."
            action={
              <button onClick={() => refetch()} className="text-xs text-brand-600 hover:text-brand-500">
                Retry
              </button>
            }
          />
        ) : !data?.content?.length ? (
          <EmptyState
            icon={<ScrollText className="w-5 h-5" />}
            title="No logs found"
            description={search || severity ? 'Try adjusting the filters.' : 'No audit events have been recorded yet.'}
            action={
              (search || severity) ? (
                <button
                  onClick={() => { handleClearSearch(); setSeverity('') }}
                  className="text-xs text-brand-600 hover:text-brand-500"
                >
                  Clear filters
                </button>
              ) : undefined
            }
          />
        ) : (
          <div className="divide-y divide-slate-200/60">
            {data.content.map((event: AuditEvent) => (
              <LogRow
                key={event.id}
                event={event}
                expanded={expanded === event.id}
                onToggle={() => toggleExpand(event.id)}
                onRunClick={event.runId ? () => navigate(`/runs/${event.runId}`) : undefined}
              />
            ))}
          </div>
        )}
      </Card>

      {/* ── Pagination ─────────────────────────────────────────────── */}
      {(total > PAGE_SIZE) && (
        <div className="flex items-center justify-between px-1">
          <p className="text-xs text-slate-500">
            Page {page + 1} of {totalPages} · {total.toLocaleString()} events
          </p>
          <div className="flex items-center gap-2">
            <button
              onClick={() => setPage((p) => Math.max(0, p - 1))}
              disabled={page === 0 || isFetching}
              className="p-1.5 rounded-lg text-slate-600 hover:text-slate-900 hover:bg-slate-100 transition-colors disabled:opacity-30 disabled:cursor-not-allowed"
              aria-label="Previous page"
            >
              <ChevronLeft className="w-4 h-4" />
            </button>

            {/* Page number pills — show up to 5 around the current page */}
            <div className="flex items-center gap-1">
              {getPaginationRange(page, totalPages).map((p, i) =>
                p === '…' ? (
                  <span key={`ellipsis-${i}`} className="px-1 text-slate-600 text-xs">…</span>
                ) : (
                  <button
                    key={p}
                    onClick={() => setPage(p as number)}
                    className={`w-7 h-7 rounded-lg text-xs font-medium transition-colors ${
                      p === page
                        ? 'bg-brand-600 text-white'
                        : 'text-slate-600 hover:text-slate-900 hover:bg-slate-100'
                    }`}
                  >
                    {(p as number) + 1}
                  </button>
                )
              )}
            </div>

            <button
              onClick={() => setPage((p) => Math.min(totalPages - 1, p + 1))}
              disabled={page >= totalPages - 1 || isFetching}
              className="p-1.5 rounded-lg text-slate-600 hover:text-slate-900 hover:bg-slate-100 transition-colors disabled:opacity-30 disabled:cursor-not-allowed"
              aria-label="Next page"
            >
              <ChevronRight className="w-4 h-4" />
            </button>
          </div>
        </div>
      )}
    </div>
  )
}

// ── Log row ───────────────────────────────────────────────────────────────

interface LogRowProps {
  event:      AuditEvent
  expanded:   boolean
  onToggle:   () => void
  onRunClick?: (() => void) | undefined
}

function LogRow({ event, expanded, onToggle, onRunClick }: LogRowProps) {
  const s = SEVERITY_STYLES[event.severity] ?? SEVERITY_STYLES.DEBUG

  return (
    <div className={`${s.row} transition-colors`}>
      {/* ── Main row ─────────────────────────────────────────── */}
      <button
        onClick={onToggle}
        className="w-full text-left px-3 sm:px-4 py-2.5 hover:bg-slate-100/40 transition-colors"
      >
        <div className="flex items-start gap-2 sm:gap-3 min-w-0">
          {/* Severity dot */}
          <span className={`mt-1.5 w-2 h-2 rounded-full flex-shrink-0 ${s.dot}`} />

          {/* Timestamp */}
          <span className="text-xs font-mono text-slate-500 flex-shrink-0 mt-0.5 hidden sm:inline w-36">
            {formatDateTime(event.occurredAt)}
          </span>

          {/* Severity badge */}
          <span className="flex-shrink-0 mt-0.5">
            <SeverityBadge severity={event.severity} />
          </span>

          {/* Message */}
          <span className={`text-sm text-slate-800 flex-1 min-w-0 text-left leading-snug ${expanded ? '' : 'truncate'}`}>
            {event.message}
          </span>

          {/* Expand chevron */}
          <ChevronRight className={`w-3.5 h-3.5 text-slate-600 flex-shrink-0 mt-0.5 transition-transform ${expanded ? 'rotate-90' : ''}`} />
        </div>

        {/* Mobile timestamp */}
        <div className="ml-5 mt-0.5 sm:hidden">
          <span className="text-xs font-mono text-slate-600">{formatDateTime(event.occurredAt)}</span>
        </div>
      </button>

      {/* ── Expanded detail panel ─────────────────────────────── */}
      {expanded && (
        <div className="px-4 sm:px-6 pb-3 pt-1 space-y-2 border-t border-slate-200/60">
          <dl className="grid grid-cols-1 sm:grid-cols-2 gap-x-6 gap-y-1.5 text-xs">
            <Detail label="Event Type" value={event.eventType} mono />
            <Detail label="Source"     value={event.source}    mono />
            <Detail label="Time"       value={formatDateTime(event.occurredAt)} mono />
            {event.runId && (
              <div>
                <dt className="text-slate-500 mb-0.5">Run</dt>
                <dd>
                  <button
                    onClick={(e) => { e.stopPropagation(); onRunClick?.() }}
                    className="text-brand-600 hover:text-brand-500 font-mono transition-colors"
                  >
                    {event.runId.slice(0, 8)}… →
                  </button>
                </dd>
              </div>
            )}
          </dl>

          {event.eventData && (
            <div>
              <p className="text-xs text-slate-500 mb-1">Event Data</p>
              <pre className="text-xs font-mono text-slate-700 bg-white border border-slate-200 rounded-lg p-3 overflow-x-auto whitespace-pre-wrap break-all">
                {formatEventData(event.eventData)}
              </pre>
            </div>
          )}
        </div>
      )}
    </div>
  )
}

function Detail({ label, value, mono }: { label: string; value: string; mono?: boolean }) {
  return (
    <div>
      <dt className="text-slate-500 mb-0.5">{label}</dt>
      <dd className={`text-slate-700 break-all ${mono ? 'font-mono' : ''}`}>{value || '—'}</dd>
    </div>
  )
}

// ── Helpers ───────────────────────────────────────────────────────────────

function formatEventData(raw: string): string {
  try {
    return JSON.stringify(JSON.parse(raw), null, 2)
  } catch {
    return raw
  }
}

function getPaginationRange(current: number, total: number): (number | '…')[] {
  if (total <= 7) return Array.from({ length: total }, (_, i) => i)
  const result: (number | '…')[] = []
  const addPage = (p: number) => { if (!result.includes(p)) result.push(p) }
  addPage(0)
  if (current > 3)          result.push('…')
  for (let i = Math.max(1, current - 1); i <= Math.min(total - 2, current + 1); i++) addPage(i)
  if (current < total - 4)  result.push('…')
  addPage(total - 1)
  return result
}
