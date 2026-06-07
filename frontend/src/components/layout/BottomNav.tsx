import { NavLink } from 'react-router-dom'
import { BarChart2, Activity, Settings } from 'lucide-react'

/**
 * Mobile bottom tab bar — hidden on md+ screens.
 *
 * Design principle: Standard mobile tab bar pattern.
 * 44px touch targets for each tab (Apple HIG recommendation).
 * Fixed to bottom, sits above system navigation on Android/iOS.
 */
export default function BottomNav() {
  const tabClass = ({ isActive }: { isActive: boolean }) =>
    `flex flex-col items-center justify-center gap-0.5 flex-1 py-2 text-xs font-medium transition-colors ${
      isActive ? 'text-brand-400' : 'text-slate-500 hover:text-slate-300'
    }`

  return (
    <nav className="md:hidden fixed bottom-0 left-0 right-0 z-50 bg-surface-900 border-t border-slate-800 safe-area-inset-bottom">
      <div className="flex items-center">
        <NavLink to="/dashboard" className={tabClass} end>
          <BarChart2 className="w-5 h-5" />
          <span>Dashboard</span>
        </NavLink>

        <NavLink to="/runs" className={tabClass}>
          <Activity className="w-5 h-5" />
          <span>Runs</span>
        </NavLink>

        <button
          className="flex flex-col items-center justify-center gap-0.5 flex-1 py-2 text-xs font-medium text-slate-500 hover:text-slate-300 transition-colors"
          aria-label="Settings"
        >
          <Settings className="w-5 h-5" />
          <span>Settings</span>
        </button>
      </div>
    </nav>
  )
}
