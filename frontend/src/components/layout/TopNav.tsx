import { Link, useLocation } from 'react-router-dom'
import { Activity, BarChart2, Settings } from 'lucide-react'
import { useWsStatus } from '@/store/wsStore'

/**
 * Top navigation bar.
 *
 * Mobile: Logo + connection status indicator (compact)
 * Desktop: Logo + nav links + connection status
 */
export default function TopNav() {
  const location = useLocation()
  const wsStatus = useWsStatus()

  const isActive = (path: string) =>
    location.pathname.startsWith(path)
      ? 'text-brand-400 border-b-2 border-brand-400'
      : 'text-slate-400 hover:text-slate-100'

  const dotClass =
    wsStatus === 'connected'  ? 'bg-green-400' :
    wsStatus === 'connecting' ? 'bg-yellow-400 animate-pulse' :
    wsStatus === 'error'      ? 'bg-red-400' :
    'bg-slate-500'

  const wsLabel =
    wsStatus === 'connected'  ? 'Live' :
    wsStatus === 'connecting' ? 'Connecting' :
    wsStatus === 'error'      ? 'Error' :
    'Offline'

  return (
    <header className="sticky top-0 z-50 bg-surface-900 border-b border-slate-800 shadow-lg">
      <div className="max-w-7xl mx-auto px-3 sm:px-4 md:px-6 lg:px-8">
        <div className="flex items-center justify-between h-14 md:h-16">

          {/* Logo */}
          <Link to="/dashboard" className="flex items-center gap-2 touch-target">
            <Activity className="w-5 h-5 text-brand-400" />
            <span className="font-semibold text-sm sm:text-base tracking-tight">
              <span className="text-brand-400">Live</span>
              <span className="text-slate-100"> Algo</span>
            </span>
          </Link>

          {/* Desktop nav links */}
          <nav className="hidden md:flex items-center gap-6">
            <Link
              to="/dashboard"
              className={`flex items-center gap-1.5 text-sm font-medium pb-0.5 transition-colors ${isActive('/dashboard')}`}
            >
              <BarChart2 className="w-4 h-4" />
              Dashboard
            </Link>
            <Link
              to="/runs"
              className={`flex items-center gap-1.5 text-sm font-medium pb-0.5 transition-colors ${isActive('/runs')}`}
            >
              <Activity className="w-4 h-4" />
              Runs
            </Link>
          </nav>

          {/* Connection status + settings */}
          <div className="flex items-center gap-3">
            <div className="flex items-center gap-1.5">
              <span className={`w-2 h-2 rounded-full ${dotClass}`} aria-label={wsLabel} />
              <span className="hidden sm:inline text-xs text-slate-500">{wsLabel}</span>
            </div>
            <button
              className="p-1.5 rounded-lg text-slate-400 hover:text-slate-100 hover:bg-slate-800 transition-colors touch-target"
              aria-label="Settings"
            >
              <Settings className="w-4 h-4" />
            </button>
          </div>

        </div>
      </div>
    </header>
  )
}
