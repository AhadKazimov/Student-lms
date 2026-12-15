import type { ReactNode } from 'react'
import { Navigate, useLocation } from 'react-router'
import type { Role } from '../api/types'
import { ChoosePasswordPage } from '../pages/ChoosePasswordPage'
import { useAuth } from './useAuth'
import { t } from '../i18n'

/** Shows its children only to a logged-in user with one of the given roles. */
export function RequireAuth({ roles, children }: { roles?: Role[]; children: ReactNode }) {
  const { user, loading, error, retry } = useAuth()
  const location = useLocation()

  if (loading) {
    return <p className="center muted" role="status">{t('common.loading')}</p>
  }
  if (error) {
    return (
      <div className="center">
        <p className="error" role="alert">{error}</p>
        <button type="button" onClick={retry}>{t('common.tryAgain')}</button>
      </div>
    )
  }
  if (!user) {
    return <Navigate to="/login" replace state={{ from: location.pathname }} />
  }
  if (user.mustChangePassword) {
    // Logged in with a one-time code (or a starting password): nothing else works until a new one is chosen.
    return <ChoosePasswordPage />
  }
  if (roles && !roles.includes(user.role)) {
    // A page of another role: go to your own home page.
    return <Navigate to="/" replace />
  }
  return <>{children}</>
}
