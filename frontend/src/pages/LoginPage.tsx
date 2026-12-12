import { useQuery } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
import { Navigate, useLocation, useNavigate, useSearchParams } from 'react-router'
import { fetchSsoInfo } from '../api/endpoints'
import { useAuth } from '../auth/useAuth'

/** Why a Microsoft sign-in did not get in (the backend sends the reason in ?sso=). */
const SSO_PROBLEMS: Record<string, string> = {
  no_account: 'No LMS account matches your Microsoft account. Ask the administrator to add you with the same email address.',
  deactivated: 'Your LMS account is deactivated.',
  other_tenant: 'Only university accounts can sign in here.',
  linked_elsewhere: 'Your LMS account is already linked to a different Microsoft account. Ask the administrator.',
  incomplete: 'Microsoft did not send the details needed to find your account. Ask the administrator.',
  failed: 'Signing in with Microsoft did not work. Please try again.',
}

export function LoginPage() {
  const { user, expired, login } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const from = (location.state as { from?: string } | null)?.from ?? '/'

  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const [params] = useSearchParams()
  const ssoProblem = params.get('sso') ? (SSO_PROBLEMS[params.get('sso')!] ?? SSO_PROBLEMS.failed) : null
  const sso = useQuery({ queryKey: ['sso-info'], queryFn: fetchSsoInfo, staleTime: Infinity, retry: false })

  if (user) {
    return <Navigate to={from} replace />
  }

  async function onSubmit(e: FormEvent) {
    e.preventDefault()
    setError(null)
    setBusy(true)
    try {
      await login(email.trim(), password)
      navigate(from, { replace: true })
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Login failed')
    } finally {
      setBusy(false)
    }
  }

  return (
    <main className="login">
      <form className="card login-card" onSubmit={onSubmit} noValidate>
        <h1>Student LMS</h1>
        <p className="muted">Log in with your university account.</p>
        {expired && !error && (
          <p className="notice" role="status">Your session ended. Please log in again.</p>
        )}
        {ssoProblem && <p className="error" role="alert">{ssoProblem}</p>}
        {sso.data?.enabled && (
          <>
            {/* A full page load: the browser goes to Microsoft and comes back to /login/sso. */}
            <a className="button sso" href="/oauth2/authorization/microsoft">Sign in with Microsoft</a>
            <p className="muted small or">
              {sso.data.passwordsForAdminsOnly ? 'Administrators can also log in with a password:' : 'or log in with your password:'}
            </p>
          </>
        )}
        <label>
          Email
          <input type="email" autoComplete="username" value={email} required autoFocus
                 onChange={(e) => setEmail(e.target.value)} />
        </label>
        <label>
          Password
          <input type="password" autoComplete="current-password" value={password} required
                 onChange={(e) => setPassword(e.target.value)} />
        </label>
        <p className="muted small">Got a one-time code from the admin? Enter it as your password.</p>
        {error && <p className="error" role="alert">{error}</p>}
        <button type="submit" disabled={busy || !email.trim() || !password}>
          {busy ? 'Logging in…' : 'Log in'}
        </button>
      </form>
    </main>
  )
}
