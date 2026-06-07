import { Routes, Route, Navigate } from 'react-router-dom'
import Layout from '@/components/layout/Layout'
import DashboardPage from '@/pages/DashboardPage'
import RunsPage from '@/pages/RunsPage'
import RunDetailPage from '@/pages/RunDetailPage'
import NotFoundPage from '@/pages/NotFoundPage'

/**
 * App routing structure.
 *
 * Route hierarchy:
 *   /               → redirect to /dashboard
 *   /dashboard      → live P&L + active runs overview
 *   /runs           → run management list
 *   /runs/:id       → single run detail (legs, orders, audit)
 *   *               → 404
 *
 * All routes are nested under Layout (persistent nav + mobile bottom bar).
 */
function App() {
  return (
    <Routes>
      <Route path="/" element={<Layout />}>
        <Route index element={<Navigate to="/dashboard" replace />} />
        <Route path="dashboard" element={<DashboardPage />} />
        <Route path="runs" element={<RunsPage />} />
        <Route path="runs/:id" element={<RunDetailPage />} />
        <Route path="*" element={<NotFoundPage />} />
      </Route>
    </Routes>
  )
}

export default App
