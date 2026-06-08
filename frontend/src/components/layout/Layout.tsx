import { Outlet } from 'react-router-dom'
import TopNav from './TopNav'
import BottomNav from './BottomNav'
import { useWebSocketConnection } from '@/hooks/useWebSocketConnection'

/**
 * Shell layout — persistent across all routes.
 *
 * Mobile:  TopNav (minimal) + content + BottomNav (tab bar)
 * Desktop: TopNav (full) + content (no bottom nav)
 *
 * This pattern is standard on mobile trading apps (like Kite, Groww).
 */
export default function Layout() {
  useWebSocketConnection()

  return (
    <div className="flex flex-col min-h-screen bg-surface-950">
      {/* Top navigation */}
      <TopNav />

      {/* Page content — flex-1 fills remaining height */}
      <main className="flex-1 overflow-y-auto pb-16 md:pb-0">
        {/* Max width container, centered on large screens */}
        <div className="max-w-7xl mx-auto px-3 sm:px-4 md:px-6 lg:px-8 py-4">
          <Outlet />
        </div>
      </main>

      {/* Bottom nav — mobile only (hidden md+) */}
      <BottomNav />
    </div>
  )
}
