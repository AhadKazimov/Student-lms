import type { ReactNode } from 'react'
import { Navigate, useLocation } from 'react-router'
import type { Role } from '../api/types'
import { useAuth } from './useAuth'

/** Shows its children only to a logged-in user with one of the given roles. */
export function RequireAuth({ roles, children }: { roles?: Role[]; children: ReactNode }) {
  const { user, loading, error, retry } = useAuth()
  const location = useLocation()

  if (loading) {
    return <p className="center muted" role="status">Loading…</p>
  }
  if (error) {
    return (
      <div className="center">
        <p className="error" role="alert">{error}</p>
        <button type="button" onClick={retry}>Try again</button>
      </div>
    )
  }
  if (!user) {
    return <Navigate to="/login" replace state={{ from: location.pathname }} />
  }
  if (roles && !roles.includes(user.role)) {
    // Admins have no screens yet; a student or teacher on the other role's page goes to their home.
    return <Navigate to={user.role === 'ADMIN' ? '/not-yet' : '/'} replace />
  }
  return <>{children}</>
}
