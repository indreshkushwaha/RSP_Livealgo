import { Link } from 'react-router-dom'
import { Home } from 'lucide-react'

export default function NotFoundPage() {
  return (
    <div className="flex flex-col items-center justify-center min-h-[60vh] text-center px-4">
      <p className="text-6xl font-mono font-bold text-slate-700">404</p>
      <h1 className="text-xl font-semibold text-slate-700 mt-4">Page not found</h1>
      <p className="text-slate-500 mt-2 text-sm">The page you're looking for doesn't exist.</p>
      <Link
        to="/dashboard"
        className="mt-6 flex items-center gap-2 px-4 py-2.5 rounded-lg bg-brand-600 text-white text-sm font-medium hover:bg-brand-500 transition-colors touch-target"
      >
        <Home className="w-4 h-4" />
        Go to Dashboard
      </Link>
    </div>
  )
}
