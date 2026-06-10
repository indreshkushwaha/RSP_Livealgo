import { Link, useLocation, useNavigate } from 'react-router-dom'
import { Activity, BarChart2, LogOut, ScrollText, Settings } from 'lucide-react'
import { useWsStatus } from '@/store/wsStore'
import { useAuthStore } from '@/store/authStore'

/**
 * Top navigation bar.
 *
 * Mobile: Logo + connection status indicator (compact)
 * Desktop: Logo + nav links + connection status
 */
export default function TopNav() {
  const location = useLocation()
  const navigate = useNavigate()
  const wsStatus = useWsStatus()
  const user = useAuthStore((s) => s.user)
  const clearAuth = useAuthStore((s) => s.clearAuth)

  const handleLogout = () => {
    clearAuth()
    navigate('/login', { replace: true })
  }

  const isActive = (path: string) =>
    location.pathname.startsWith(path)
      ? 'text-brand-600 border-b-2 border-brand-600'
      : 'text-slate-600 hover:text-slate-900'

  const dotClass =
    wsStatus === 'connected'  ? 'bg-green-500' :
    wsStatus === 'connecting' ? 'bg-yellow-500 animate-pulse' :
    wsStatus === 'error'      ? 'bg-red-500' :
    'bg-slate-400'

  const wsLabel =
    wsStatus === 'connected'  ? 'Live' :
    wsStatus === 'connecting' ? 'Connecting' :
    wsStatus === 'error'      ? 'Error' :
    'Offline'

  return (
    <header className="sticky top-0 z-50 bg-white border-b border-slate-200 shadow-sm">
      <div className="max-w-7xl mx-auto px-3 sm:px-4 md:px-6 lg:px-8">
        <div className="flex items-center justify-between h-14 md:h-16">

          {/* Logo */}
          <Link to="/dashboard" className="flex items-center gap-2 touch-target">
            <Activity className="w-5 h-5 text-brand-600" />
            <span className="font-semibold text-sm sm:text-base tracking-tight">
              <span className="text-brand-600">Live</span>
              <span className="text-slate-900"> Algo</span>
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
            <Link
              to="/logs"
              className={`flex items-center gap-1.5 text-sm font-medium pb-0.5 transition-colors ${isActive('/logs')}`}
            >
              <ScrollText className="w-4 h-4" />
              Logs
            </Link>
          </nav>

          {/* Connection status + user + settings */}
          <div className="flex items-center gap-3">
            {user && (
              <span className="hidden sm:inline text-xs text-slate-500 truncate max-w-[120px]">
                {user.displayName}
              </span>
            )}
            <div className="flex items-center gap-1.5">
              <span className={`w-2 h-2 rounded-full ${dotClass}`} aria-label={wsLabel} />
              <span className="hidden sm:inline text-xs text-slate-500">{wsLabel}</span>
            </div>
            <Link
              to="/settings"
              className={`p-1.5 rounded-lg transition-colors touch-target ${isActive('/settings') ? 'text-brand-600 bg-slate-100' : 'text-slate-600 hover:text-slate-900 hover:bg-slate-100'}`}
              aria-label="Settings"
            >
              <Settings className="w-4 h-4" />
            </Link>
            <button
              onClick={handleLogout}
              className="p-1.5 rounded-lg text-slate-600 hover:text-slate-900 hover:bg-slate-100 transition-colors touch-target"
              aria-label="Sign out"
            >
              <LogOut className="w-4 h-4" />
            </button>
          </div>

        </div>
      </div>
    </header>
  )
}
